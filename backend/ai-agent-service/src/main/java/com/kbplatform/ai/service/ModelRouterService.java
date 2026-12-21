package com.kbplatform.ai.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kbplatform.ai.model.AiModels.CitationItem;
import com.kbplatform.ai.model.AiModels.EmbeddingResult;
import com.kbplatform.ai.model.AiModels.StreamOutcome;
import com.kbplatform.common.api.R;
import com.kbplatform.common.constant.SecurityConstants;
import com.kbplatform.common.dto.SharedDtos.AiPermSummaryDTO;
import com.kbplatform.common.dto.SharedDtos.ModelConfigDTO;
import com.kbplatform.common.security.UserPrincipal;
import com.kbplatform.common.util.TraceIdHolder;
import com.kbplatform.common.util.VectorMath;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.function.Consumer;

@Service
public class ModelRouterService {
    private static final Logger log = LoggerFactory.getLogger(ModelRouterService.class);

    private final ObjectMapper objectMapper;
    private final RestClient restClient;
    private final HttpClient httpClient;
    private final String systemUrl;
    private final String internalToken;
    private final String defaultProvider;

    public ModelRouterService(
            ObjectMapper objectMapper,
            @Value("${app.services.system-url:http://127.0.0.1:8081}") String systemUrl,
            @Value("${app.internal-token:kb-internal-dev-token-change-in-prod}") String internalToken,
            @Value("${app.ai.default-provider:mock}") String defaultProvider) {
        this.objectMapper = objectMapper;
        this.restClient = RestClient.create();
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        this.systemUrl = systemUrl;
        this.internalToken = internalToken;
        this.defaultProvider = defaultProvider;
    }

    public AiPermSummaryDTO loadAiPerms(UserPrincipal user) {
        try {
            R<AiPermSummaryDTO> resp = restClient.get()
                    .uri(systemUrl + "/internal/ai-perms?roleIds={rids}&roleCodes={rcodes}",
                            user.roleIdsHeader(), user.roleCodesHeader())
                    .header(SecurityConstants.HEADER_INTERNAL_TOKEN, internalToken)
                    .header(SecurityConstants.HEADER_TRACE_ID, TraceIdHolder.getOrEmpty())
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            if (resp != null && resp.data() != null) {
                return resp.data();
            }
        } catch (Exception ex) {
            log.warn("Failed fetching AI perms from system-service: {}", ex.getMessage());
        }
        return new AiPermSummaryDTO(List.of(), List.of());
    }

    public List<ModelConfigDTO> loadModels(String purpose) {
        try {
            R<List<ModelConfigDTO>> resp = restClient.get()
                    .uri(systemUrl + "/internal/models/active?purpose={p}", purpose)
                    .header(SecurityConstants.HEADER_INTERNAL_TOKEN, internalToken)
                    .header(SecurityConstants.HEADER_TRACE_ID, TraceIdHolder.getOrEmpty())
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            if (resp != null && resp.data() != null && !resp.data().isEmpty()) {
                return resp.data();
            }
        } catch (Exception ex) {
            log.debug("system-service model config unreachable ({}), using built-in fallback", ex.getMessage());
        }
        return List.of(new ModelConfigDTO(
                0L, "内置演示 Mock 模型", defaultProvider, "mock://local", "",
                "kb-agent-mock-v1", purpose, 30, 0.3, 100, true, true));
    }

    public ModelConfigDTO resolveActiveChatModel() {
        List<ModelConfigDTO> models = loadModels("CHAT");
        for (ModelConfigDTO m : models) {
            if (isUsable(m)) return m;
        }
        return new ModelConfigDTO(
                0L, "内置演示 Mock 模型", "mock", "mock://local", "",
                "kb-agent-mock-v1", "CHAT", 30, 0.3, 100, true, true);
    }

    public EmbeddingResult embed(String text) {
        List<ModelConfigDTO> models = loadModels("EMBEDDING");
        for (ModelConfigDTO m : models) {
            if ("mock".equalsIgnoreCase(m.provider())) continue;
            if (!isUsable(m)) continue;
            try {
                float[] remote = callEmbeddingApi(m, text);
                if (remote != null && remote.length > 0) {
                    return new EmbeddingResult(VectorMath.l2Normalize(remote), m.modelName(), true);
                }
            } catch (Exception ex) {
                log.warn("Remote embedding failed ({}: {}), falling back", m.modelName(), ex.getMessage());
            }
        }
        return new EmbeddingResult(VectorMath.embedLocal(text), "local-ngram-128d", false);
    }

    public StreamOutcome streamAnswer(ModelConfigDTO model,
                                      String systemPrompt,
                                      String userPrompt,
                                      List<CitationItem> citations,
                                      String fallbackText,
                                      Consumer<String> onDelta) {
        long start = System.currentTimeMillis();
        if (!"mock".equalsIgnoreCase(model.provider()) && isUsable(model)) {
            try {
                return streamRemoteOpenAiCompat(model, systemPrompt, userPrompt, start, onDelta);
            } catch (Exception ex) {
                log.warn("Remote LLM stream failed ({}: {}), degrading to mock answer", model.modelName(), ex.getMessage());
            }
        }
        // Mock streaming answer with realistic typewriter deltas
        return streamMock(fallbackText, model, start, onDelta);
    }

    private boolean isUsable(ModelConfigDTO m) {
        if (m == null || Boolean.FALSE.equals(m.status())) return false;
        String p = m.provider() == null ? "" : m.provider().toLowerCase(Locale.ROOT);
        if ("mock".equals(p)) return true;
        if ("ollama".equals(p)) {
            return m.baseUrl() != null && !m.baseUrl().isBlank() && !m.baseUrl().contains("mock://");
        }
        String keyRef = m.apiKeyRef();
        if (keyRef == null || keyRef.isBlank()) return false;
        String key = System.getenv(keyRef);
        return key != null && !key.isBlank();
    }

    private float[] callEmbeddingApi(ModelConfigDTO m, String text) throws Exception {
        String p = m.provider().toLowerCase(Locale.ROOT);
        String url;
        Map<String, Object> body;
        HttpRequest.Builder req = HttpRequest.newBuilder().timeout(Duration.ofSeconds(Math.min(30, m.timeoutSeconds())));
        if ("ollama".equals(p)) {
            url = trimSlash(m.baseUrl()) + "/api/embeddings";
            body = Map.of("model", m.modelName(), "prompt", text);
        } else {
            url = trimSlash(m.baseUrl()) + "/embeddings";
            body = Map.of("model", m.modelName(), "input", text);
            String key = System.getenv(m.apiKeyRef());
            req.header("Authorization", "Bearer " + key);
        }
        req.uri(URI.create(url))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)));
        HttpResponse<String> resp = httpClient.send(req.build(), HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() >= 400) {
            throw new IllegalStateException("HTTP " + resp.statusCode());
        }
        JsonNode root = objectMapper.readTree(resp.body());
        JsonNode arr = "ollama".equals(p) ? root.path("embedding") : root.path("data").path(0).path("embedding");
        if (!arr.isArray() || arr.isEmpty()) return null;
        float[] vec = new float[arr.size()];
        for (int i = 0; i < arr.size(); i++) vec[i] = (float) arr.get(i).asDouble();
        return vec;
    }

    private StreamOutcome streamRemoteOpenAiCompat(ModelConfigDTO m,
                                                   String systemPrompt,
                                                   String userPrompt,
                                                   long start,
                                                   Consumer<String> onDelta) throws Exception {
        String p = m.provider().toLowerCase(Locale.ROOT);
        String url = "ollama".equals(p) && !m.baseUrl().endsWith("/v1")
                ? trimSlash(m.baseUrl()) + "/v1/chat/completions"
                : trimSlash(m.baseUrl()) + "/chat/completions";

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("model", m.modelName());
        payload.put("stream", true);
        payload.put("temperature", m.temperature() == null ? 0.3 : m.temperature());
        payload.put("messages", List.of(
                Map.of("role", "system", "content", systemPrompt),
                Map.of("role", "user", "content", userPrompt)
        ));

        HttpRequest.Builder req = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(Math.max(15, m.timeoutSeconds())))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload)));
        if (!"ollama".equals(p)) {
            String key = System.getenv(m.apiKeyRef());
            req.header("Authorization", "Bearer " + key);
        }
        HttpResponse<java.io.InputStream> resp = httpClient.send(req.build(), HttpResponse.BodyHandlers.ofInputStream());
        if (resp.statusCode() >= 400) {
            throw new IllegalStateException("LLM HTTP " + resp.statusCode());
        }

        StringBuilder full = new StringBuilder();
        int ttft = -1;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(resp.body(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.startsWith("data:")) continue;
                String data = line.substring(5).trim();
                if ("[DONE]".equals(data) || data.isEmpty()) break;
                JsonNode node = objectMapper.readTree(data);
                String delta = node.path("choices").path(0).path("delta").path("content").asText("");
                if (!delta.isEmpty()) {
                    if (ttft < 0) ttft = (int) (System.currentTimeMillis() - start);
                    full.append(delta);
                    onDelta.accept(delta);
                }
            }
        }
        int promptTokens = Math.max(10, (systemPrompt.length() + userPrompt.length()) / 2);
        int compTokens = Math.max(1, full.length() / 2);
        return new StreamOutcome(promptTokens, compTokens, Math.max(1, ttft), m.modelName(), m.provider());
    }

    private StreamOutcome streamMock(String text, ModelConfigDTO model, long start, Consumer<String> onDelta) {
        int ttft = -1;
        int step = 8;
        for (int i = 0; i < text.length(); i += step) {
            String chunk = text.substring(i, Math.min(text.length(), i + step));
            if (ttft < 0) ttft = (int) Math.max(12, System.currentTimeMillis() - start);
            onDelta.accept(chunk);
            try {
                Thread.sleep(18);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        int promptTokens = 120 + (text.length() / 4);
        int compTokens = Math.max(8, text.length() / 2);
        String usedModel = "mock".equalsIgnoreCase(model.provider()) ? model.modelName() : model.modelName() + " (fallback:mock)";
        String usedProvider = "mock".equalsIgnoreCase(model.provider()) ? "mock" : "mock-fallback";
        return new StreamOutcome(promptTokens, compTokens, Math.max(12, ttft), usedModel, usedProvider);
    }

    private String trimSlash(String s) {
        return s.endsWith("/") ? s.substring(0, s.length() - 1) : s;
    }

    public List<Map<String, Object>> parseToolCallsJson(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            return List.of();
        }
    }
}
