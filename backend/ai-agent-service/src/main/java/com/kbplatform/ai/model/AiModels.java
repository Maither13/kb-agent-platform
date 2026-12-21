package com.kbplatform.ai.model;

import java.util.List;
import java.util.Map;

public final class AiModels {
    private AiModels() {}

    public record CitationItem(
            int index,
            String chunkId,
            String kbId,
            String docId,
            String docName,
            int pageNo,
            String heading,
            String snippet,
            double score
    ) {}

    public record ToolCallRecord(
            String callId,
            String toolName,
            Map<String, Object> args,
            String argsSummary,
            String status,
            String resultSummary,
            int durationMs
    ) {}

    public record ChatReq(
            Long sessionId,
            Long kbId,
            String question,
            String modelConfigId
    ) {}

    public record FeedbackReq(
            Long messageId,
            Long sessionId,
            int rating,
            String comment
    ) {}

    public record ToolIntent(
            String toolName,
            Map<String, Object> args
    ) {}

    public record EmbeddingResult(
            float[] vector,
            String modelName,
            boolean denseRemote
    ) {}

    public record StreamOutcome(
            int promptTokens,
            int completionTokens,
            int ttftMs,
            String usedModel,
            String usedProvider
    ) {}

    public record RagSearchResult(
            List<CitationItem> citations,
            boolean denied,
            String deniedMessage
    ) {}
}
