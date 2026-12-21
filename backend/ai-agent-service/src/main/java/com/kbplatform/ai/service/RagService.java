package com.kbplatform.ai.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kbplatform.ai.model.AiModels.CitationItem;
import com.kbplatform.ai.model.AiModels.EmbeddingResult;
import com.kbplatform.ai.model.AiModels.RagSearchResult;
import com.kbplatform.common.dto.SharedDtos.IngestDocCmd;
import com.kbplatform.common.util.SnowflakeId;
import com.kbplatform.common.util.TextChunker;
import com.kbplatform.common.util.VectorMath;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.*;

@Service
public class RagService {
    private static final Logger log = LoggerFactory.getLogger(RagService.class);

    private final JdbcTemplate jdbcTemplate;
    private final ModelRouterService modelRouter;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final int defaultTopK;
    private final double remoteThreshold;
    private final double localThreshold;
    private final String vectorStoreType;
    private final String qdrantUrl;
    private final String qdrantCollection;
    private final String qdrantApiKey;

    public RagService(
            JdbcTemplate jdbcTemplate,
            ModelRouterService modelRouter,
            ObjectMapper objectMapper,
            @Value("${app.ai.rag.top-k:5}") int defaultTopK,
            @Value("${app.ai.rag.score-threshold:0.65}") double remoteThreshold,
            @Value("${app.ai.rag.local-score-threshold:0.28}") double localThreshold,
            @Value("${app.ai.vector-store.type:embedded}") String vectorStoreType,
            @Value("${app.ai.vector-store.qdrant-url:http://127.0.0.1:6333}") String qdrantUrl,
            @Value("${app.ai.vector-store.qdrant-collection:kb_chunks}") String qdrantCollection,
            @Value("${app.ai.vector-store.qdrant-api-key:}") String qdrantApiKey) {
        this.jdbcTemplate = jdbcTemplate;
        this.modelRouter = modelRouter;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        this.defaultTopK = defaultTopK;
        this.remoteThreshold = remoteThreshold;
        this.localThreshold = localThreshold;
        this.vectorStoreType = vectorStoreType;
        this.qdrantUrl = qdrantUrl;
        this.qdrantCollection = qdrantCollection;
        this.qdrantApiKey = qdrantApiKey;
    }

    @Transactional
    public int ingest(IngestDocCmd cmd) throws Exception {
        int chunkSize = cmd.chunkSize() == null ? 600 : cmd.chunkSize();
        int overlap = cmd.chunkOverlap() == null ? 100 : cmd.chunkOverlap();
        List<TextChunker.ChunkSegment> segments = TextChunker.split(cmd.content(), chunkSize, overlap);
        jdbcTemplate.update("DELETE FROM kb_chunk WHERE doc_id = ?", cmd.docId());

        for (TextChunker.ChunkSegment seg : segments) {
            long chunkId = SnowflakeId.nextId();
            String embedInput = (seg.heading().isBlank() ? "" : seg.heading() + " ") + seg.content();
            EmbeddingResult emb = modelRouter.embed(embedInput);
            String vecJson = objectMapper.writeValueAsString(emb.vector());
            jdbcTemplate.update("""
                    INSERT INTO kb_chunk (id, kb_id, doc_id, doc_name, chunk_index, page_no, heading, content, embedding_json, token_count)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, chunkId, cmd.kbId(), cmd.docId(), cmd.docName(), seg.chunkIndex(), seg.pageNo(),
                    seg.heading(), seg.content(), vecJson, seg.tokenCount());
            if ("qdrant".equalsIgnoreCase(vectorStoreType) && emb.denseRemote()) {
                tryUpsertQdrant(chunkId, cmd.kbId(), cmd.docId(), cmd.docName(), seg, emb.vector());
            }
        }
        jdbcTemplate.update("UPDATE kb_document SET parse_status = 'READY', chunk_count = ?, error_msg = NULL WHERE id = ?",
                segments.size(), cmd.docId());
        return segments.size();
    }

    public RagSearchResult search(String query, List<Long> allowedKbIds, Long requestedKbId, Integer topKOpt) {
        if (allowedKbIds == null || allowedKbIds.isEmpty()) {
            return new RagSearchResult(List.of(), true, "当前角色未授权访问任何知识库");
        }
        List<Long> targetKbIds;
        if (requestedKbId != null) {
            if (!allowedKbIds.contains(requestedKbId)) {
                return new RagSearchResult(List.of(), true, "越权访问：当前角色无权检索知识库 ID=" + requestedKbId);
            }
            targetKbIds = List.of(requestedKbId);
        } else {
            targetKbIds = allowedKbIds;
        }

        int k = (topKOpt == null || topKOpt <= 0) ? defaultTopK : Math.min(topKOpt, 10);
        EmbeddingResult qEmb = modelRouter.embed(query);
        double threshold = qEmb.denseRemote() ? remoteThreshold : localThreshold;

        String ph = String.join(",", Collections.nCopies(targetKbIds.size(), "?"));
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT id, kb_id, doc_id, doc_name, page_no, heading, content, embedding_json
                FROM kb_chunk
                WHERE kb_id IN (%s)
                """.formatted(ph), targetKbIds.toArray());

        record Scored(Map<String, Object> row, double score) {}
        List<Scored> scored = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            String heading = Objects.toString(r.get("heading"), "");
            String content = Objects.toString(r.get("content"), "");
            double lexical = VectorMath.lexicalScore(query, heading + " " + content);
            double cosine = 0.0;
            String vecJson = Objects.toString(r.get("embedding_json"), "");
            if (!vecJson.isBlank()) {
                try {
                    float[] docVec = objectMapper.readValue(vecJson, float[].class);
                    if (docVec.length == qEmb.vector().length) {
                        cosine = VectorMath.cosineSimilarity(qEmb.vector(), docVec);
                    }
                } catch (Exception ignored) {}
            }
            double hybrid = qEmb.denseRemote()
                    ? (0.65 * cosine + 0.35 * lexical)
                    : (0.45 * cosine + 0.55 * lexical);
            if (hybrid >= threshold) {
                scored.add(new Scored(r, Math.round(hybrid * 1000.0) / 1000.0));
            }
        }
        scored.sort(Comparator.comparingDouble(Scored::score).reversed());

        List<CitationItem> citations = new ArrayList<>();
        int limit = Math.min(k, scored.size());
        for (int i = 0; i < limit; i++) {
            Map<String, Object> r = scored.get(i).row();
            String content = Objects.toString(r.get("content"), "");
            String snippet = content.length() > 160 ? content.substring(0, 160) + "..." : content;
            citations.add(new CitationItem(
                    i + 1,
                    String.valueOf(r.get("id")),
                    String.valueOf(r.get("kb_id")),
                    String.valueOf(r.get("doc_id")),
                    String.valueOf(r.get("doc_name")),
                    ((Number) r.get("page_no")).intValue(),
                    Objects.toString(r.get("heading"), ""),
                    snippet,
                    scored.get(i).score()
            ));
        }
        return new RagSearchResult(citations, false, null);
    }

    private void tryUpsertQdrant(long chunkId, Long kbId, Long docId, String docName,
                                 TextChunker.ChunkSegment seg, float[] vector) {
        try {
            Map<String, Object> payload = Map.of(
                    "points", List.of(Map.of(
                            "id", chunkId,
                            "vector", vector,
                            "payload", Map.of(
                                    "kb_id", kbId,
                                    "doc_id", docId,
                                    "doc_name", docName,
                                    "chunk_index", seg.chunkIndex(),
                                    "page_no", seg.pageNo(),
                                    "heading", seg.heading(),
                                    "content", seg.content()
                            )
                    ))
            );
            HttpRequest.Builder req = HttpRequest.newBuilder()
                    .uri(URI.create(qdrantUrl + "/collections/" + qdrantCollection + "/points?wait=true"))
                    .timeout(Duration.ofSeconds(5))
                    .header("Content-Type", "application/json")
                    .PUT(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload)));
            if (qdrantApiKey != null && !qdrantApiKey.isBlank()) {
                req.header("api-key", qdrantApiKey);
            }
            HttpResponse<String> resp = httpClient.send(req.build(), HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() >= 400) {
                log.warn("Qdrant upsert returned HTTP {}", resp.statusCode());
            }
        } catch (Exception ex) {
            log.warn("Qdrant upsert skipped ({})", ex.getMessage());
        }
    }
}
