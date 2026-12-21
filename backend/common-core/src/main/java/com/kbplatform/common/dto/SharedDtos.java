package com.kbplatform.common.dto;

import java.util.List;

public final class SharedDtos {
    private SharedDtos() {}

    public record AiPermSummaryDTO(
            List<Long> allowedKbIds,
            List<String> allowedTools
    ) {}

    public record ModelConfigDTO(
            Long id,
            String configName,
            String provider,
            String baseUrl,
            String apiKeyRef,
            String modelName,
            String purpose,
            Integer timeoutSeconds,
            Double temperature,
            Integer weight,
            Boolean isDefault,
            Boolean status
    ) {}

    public record TicketDTO(
            Long id,
            String ticketNo,
            String title,
            String description,
            String category,
            String priority,
            String status,
            Long creatorId,
            String creatorName,
            Long assigneeId,
            String assigneeName,
            Long sourceSessionId,
            String sourceType,
            String createdAt,
            String updatedAt
    ) {}

    public record CreateTicketCmd(
            String title,
            String description,
            String category,
            String priority,
            Long sourceSessionId,
            String sourceType
    ) {}

    public record AssignTicketCmd(
            String ticketNo,
            Long assigneeId,
            String assigneeName,
            String reason
    ) {}

    public record IngestDocCmd(
            Long kbId,
            Long docId,
            String docName,
            String fileType,
            String content,
            Integer chunkSize,
            Integer chunkOverlap
    ) {}
}
