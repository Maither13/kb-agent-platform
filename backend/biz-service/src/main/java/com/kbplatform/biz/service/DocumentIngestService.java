package com.kbplatform.biz.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kbplatform.common.constant.SecurityConstants;
import com.kbplatform.common.dto.SharedDtos.IngestDocCmd;
import com.kbplatform.common.util.SnowflakeId;
import com.kbplatform.common.util.TextChunker;
import com.kbplatform.common.util.TraceIdHolder;
import com.kbplatform.common.util.VectorMath;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.nio.file.Path;
import java.util.List;

@Service
public class DocumentIngestService {
    private static final Logger log = LoggerFactory.getLogger(DocumentIngestService.class);

    private final JdbcTemplate jdbcTemplate;
    private final DocumentTextExtractor extractor;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;
    private final String internalToken;
    private final String aiAgentUrl;

    public DocumentIngestService(
            JdbcTemplate jdbcTemplate,
            DocumentTextExtractor extractor,
            ObjectMapper objectMapper,
            @Value("${app.internal-token:kb-internal-dev-token-change-in-prod}") String internalToken,
            @Value("${app.services.ai-agent-url:http://127.0.0.1:8083}") String aiAgentUrl) {
        this.jdbcTemplate = jdbcTemplate;
        this.extractor = extractor;
        this.objectMapper = objectMapper;
        this.restClient = RestClient.create();
        this.internalToken = internalToken;
        this.aiAgentUrl = aiAgentUrl;
    }

    @Async
    public void processAsync(Long kbId, Long docId, String docName, String fileType,
                             Path storagePath, int chunkSize, int chunkOverlap, String traceId) {
        TraceIdHolder.set(traceId);
        try {
            jdbcTemplate.update("UPDATE kb_document SET parse_status = 'PROCESSING', error_msg = NULL WHERE id = ?", docId);
            String text = extractor.extract(storagePath, fileType);
            if (text == null || text.isBlank()) {
                throw new IllegalStateException("文档内容为空或无法提取文本");
            }

            // Try notifying ai-agent-service for embedding router; fallback locally if unavailable
            boolean delegated = tryNotifyAiAgent(new IngestDocCmd(kbId, docId, docName, fileType, text, chunkSize, chunkOverlap), traceId);
            if (!delegated) {
                ingestLocally(kbId, docId, docName, text, chunkSize, chunkOverlap);
            }
            refreshDocCount(kbId);
        } catch (Exception ex) {
            log.error("Document parse failed docId={} err={}", docId, ex.getMessage());
            String msg = ex.getMessage() == null ? "解析失败" : ex.getMessage();
            if (msg.length() > 480) msg = msg.substring(0, 480);
            jdbcTemplate.update("UPDATE kb_document SET parse_status = 'FAILED', error_msg = ? WHERE id = ?", msg, docId);
        } finally {
            TraceIdHolder.clear();
        }
    }

    private boolean tryNotifyAiAgent(IngestDocCmd cmd, String traceId) {
        try {
            restClient.post()
                    .uri(aiAgentUrl + "/internal/rag/ingest")
                    .header(SecurityConstants.HEADER_INTERNAL_TOKEN, internalToken)
                    .header(SecurityConstants.HEADER_TRACE_ID, traceId == null ? "" : traceId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(cmd)
                    .retrieve()
                    .toBodilessEntity();
            return true;
        } catch (Exception ex) {
            log.info("ai-agent-service unavailable for ingest ({}), using local chunker + embedding fallback", ex.getMessage());
            return false;
        }
    }

    public int ingestLocally(Long kbId, Long docId, String docName, String text, int chunkSize, int chunkOverlap) throws Exception {
        List<TextChunker.ChunkSegment> segments = TextChunker.split(text, chunkSize, chunkOverlap);
        jdbcTemplate.update("DELETE FROM kb_chunk WHERE doc_id = ?", docId);
        for (TextChunker.ChunkSegment seg : segments) {
            float[] vec = VectorMath.embedLocal((seg.heading().isBlank() ? "" : seg.heading() + " ") + seg.content());
            String vecJson = objectMapper.writeValueAsString(vec);
            jdbcTemplate.update("""
                    INSERT INTO kb_chunk (id, kb_id, doc_id, doc_name, chunk_index, page_no, heading, content, embedding_json, token_count)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, SnowflakeId.nextId(), kbId, docId, docName, seg.chunkIndex(), seg.pageNo(),
                    seg.heading(), seg.content(), vecJson, seg.tokenCount());
        }
        jdbcTemplate.update("UPDATE kb_document SET parse_status = 'READY', chunk_count = ?, error_msg = NULL WHERE id = ?",
                segments.size(), docId);
        return segments.size();
    }

    public void refreshDocCount(Long kbId) {
        Integer cnt = jdbcTemplate.queryForObject("SELECT COUNT(1) FROM kb_document WHERE kb_id = ?", Integer.class, kbId);
        jdbcTemplate.update("UPDATE kb_base SET doc_count = ? WHERE id = ?", cnt == null ? 0 : cnt, kbId);
    }
}
