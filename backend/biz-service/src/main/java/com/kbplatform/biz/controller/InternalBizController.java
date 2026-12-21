package com.kbplatform.biz.controller;

import com.kbplatform.biz.service.TicketService;
import com.kbplatform.common.api.ErrorCode;
import com.kbplatform.common.api.PageResult;
import com.kbplatform.common.api.R;
import com.kbplatform.common.constant.SecurityConstants;
import com.kbplatform.common.dto.SharedDtos.AssignTicketCmd;
import com.kbplatform.common.dto.SharedDtos.CreateTicketCmd;
import com.kbplatform.common.dto.SharedDtos.TicketDTO;
import com.kbplatform.common.exception.BizException;
import com.kbplatform.common.security.UserContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/internal/tickets")
public class InternalBizController {
    private final TicketService ticketService;
    private final String internalToken;

    public InternalBizController(
            TicketService ticketService,
            @Value("${app.internal-token:kb-internal-dev-token-change-in-prod}") String internalToken) {
        this.ticketService = ticketService;
        this.internalToken = internalToken;
    }

    private void checkToken(String token) {
        if (internalToken != null && !internalToken.isBlank() && !internalToken.equals(token)) {
            throw new BizException(ErrorCode.FORBIDDEN, "内部凭证无效");
        }
    }

    @PostMapping
    public R<TicketDTO> create(
            @RequestHeader(value = SecurityConstants.HEADER_INTERNAL_TOKEN, required = false) String token,
            @RequestBody CreateTicketCmd cmd) {
        checkToken(token);
        return R.ok(ticketService.create(cmd, UserContext.require()));
    }

    @GetMapping("/{ticketNo}")
    public R<TicketDTO> query(
            @RequestHeader(value = SecurityConstants.HEADER_INTERNAL_TOKEN, required = false) String token,
            @PathVariable String ticketNo) {
        checkToken(token);
        return R.ok(ticketService.getByTicketNoAuthorized(ticketNo, UserContext.require()));
    }

    @GetMapping("/mine")
    public R<PageResult<TicketDTO>> mine(
            @RequestHeader(value = SecurityConstants.HEADER_INTERNAL_TOKEN, required = false) String token,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "10") int pageSize) {
        checkToken(token);
        return R.ok(ticketService.list(UserContext.require(), status, null, true, pageNum, pageSize));
    }

    @PutMapping("/assign")
    public R<TicketDTO> assign(
            @RequestHeader(value = SecurityConstants.HEADER_INTERNAL_TOKEN, required = false) String token,
            @RequestBody AssignTicketCmd cmd) {
        checkToken(token);
        return R.ok(ticketService.assign(cmd, UserContext.require()));
    }
}
