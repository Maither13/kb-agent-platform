package com.kbplatform.ai.controller;

import com.kbplatform.ai.service.RagService;
import com.kbplatform.common.api.ErrorCode;
import com.kbplatform.common.api.R;
import com.kbplatform.common.constant.SecurityConstants;
import com.kbplatform.common.dto.SharedDtos.IngestDocCmd;
import com.kbplatform.common.exception.BizException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/internal/rag")
public class InternalRagController {
    private final RagService ragService;
    private final String internalToken;

    public InternalRagController(
            RagService ragService,
            @Value("${app.internal-token:kb-internal-dev-token-change-in-prod}") String internalToken) {
        this.ragService = ragService;
        this.internalToken = internalToken;
    }

    @PostMapping("/ingest")
    public R<Map<String, Object>> ingest(
            @RequestHeader(value = SecurityConstants.HEADER_INTERNAL_TOKEN, required = false) String token,
            @RequestBody IngestDocCmd cmd) throws Exception {
        if (internalToken != null && !internalToken.isBlank() && !internalToken.equals(token)) {
            throw new BizException(ErrorCode.FORBIDDEN, "内部凭证无效");
        }
        int count = ragService.ingest(cmd);
        return R.ok(Map.of("chunkCount", count));
    }
}
