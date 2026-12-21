package com.kbplatform.biz.controller;

import com.kbplatform.biz.service.TicketService;
import com.kbplatform.common.api.PageResult;
import com.kbplatform.common.api.R;
import com.kbplatform.common.dto.SharedDtos.AssignTicketCmd;
import com.kbplatform.common.dto.SharedDtos.CreateTicketCmd;
import com.kbplatform.common.dto.SharedDtos.TicketDTO;
import com.kbplatform.common.security.UserContext;
import com.kbplatform.common.security.UserPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/biz/tickets")
public class TicketController {
    private final TicketService ticketService;

    public TicketController(TicketService ticketService) {
        this.ticketService = ticketService;
    }

    public record StatusReq(@NotBlank String status, String remark) {}
    public record AssignReq(@NotNull Long assigneeId, String assigneeName, String reason) {}

    @GetMapping
    public R<PageResult<Map<String, Object>>> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String category,
            @RequestParam(defaultValue = "false") boolean mineOnly,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "20") int pageSize) {
        PageResult<TicketDTO> pr = ticketService.list(UserContext.require(), status, category, mineOnly, pageNum, pageSize);
        return R.ok(PageResult.of(pr.total(), pr.pageNum(), pr.pageSize(),
                pr.records().stream().map(this::toJsMap).toList()));
    }

    @GetMapping("/{ticketNo}")
    public R<Map<String, Object>> detail(@PathVariable String ticketNo) {
        TicketDTO t = ticketService.getByTicketNoAuthorized(ticketNo, UserContext.require());
        Map<String, Object> out = toJsMap(t);
        out.put("logs", ticketService.logs(t.id()));
        return R.ok(out);
    }

    @PostMapping
    public R<Map<String, Object>> create(@RequestBody CreateTicketCmd cmd) {
        TicketDTO t = ticketService.create(cmd, UserContext.require());
        return R.ok(toJsMap(t));
    }

    @PutMapping("/{ticketNo}/assign")
    public R<Map<String, Object>> assign(@PathVariable String ticketNo, @Valid @RequestBody AssignReq req) {
        UserPrincipal op = UserContext.require();
        TicketDTO t = ticketService.assign(new AssignTicketCmd(ticketNo, req.assigneeId(), req.assigneeName(), req.reason()), op);
        return R.ok(toJsMap(t));
    }

    @PutMapping("/{id}/status")
    public R<Map<String, Object>> status(@PathVariable Long id, @Valid @RequestBody StatusReq req) {
        TicketDTO t = ticketService.changeStatus(id, req.status(), req.remark(), UserContext.require());
        return R.ok(toJsMap(t));
    }

    private Map<String, Object> toJsMap(TicketDTO t) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", String.valueOf(t.id()));
        m.put("ticketNo", t.ticketNo());
        m.put("title", t.title());
        m.put("description", t.description());
        m.put("category", t.category());
        m.put("priority", t.priority());
        m.put("status", t.status());
        m.put("creatorId", String.valueOf(t.creatorId()));
        m.put("creatorName", t.creatorName());
        m.put("assigneeId", t.assigneeId() == null ? null : String.valueOf(t.assigneeId()));
        m.put("assigneeName", t.assigneeName() == null ? "" : t.assigneeName());
        m.put("sourceSessionId", t.sourceSessionId() == null ? null : String.valueOf(t.sourceSessionId()));
        m.put("sourceType", t.sourceType());
        m.put("createdAt", t.createdAt());
        m.put("updatedAt", t.updatedAt());
        return m;
    }
}
