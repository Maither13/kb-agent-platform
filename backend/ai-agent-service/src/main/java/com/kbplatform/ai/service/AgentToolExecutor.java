package com.kbplatform.ai.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kbplatform.ai.model.AiModels.CitationItem;
import com.kbplatform.ai.model.AiModels.RagSearchResult;
import com.kbplatform.ai.model.AiModels.ToolCallRecord;
import com.kbplatform.common.api.PageResult;
import com.kbplatform.common.api.R;
import com.kbplatform.common.constant.SecurityConstants;
import com.kbplatform.common.constant.ToolConstants;
import com.kbplatform.common.dto.SharedDtos.*;
import com.kbplatform.common.security.UserPrincipal;
import com.kbplatform.common.util.TraceIdHolder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Service
public class AgentToolExecutor {
    private final RagService ragService;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;
    private final String bizUrl;
    private final String internalToken;
    private final int toolTimeoutSeconds;

    public AgentToolExecutor(
            RagService ragService,
            ObjectMapper objectMapper,
            @Value("${app.services.biz-url:http://127.0.0.1:8082}") String bizUrl,
            @Value("${app.internal-token:kb-internal-dev-token-change-in-prod}") String internalToken,
            @Value("${app.ai.agent.tool-timeout-seconds:10}") int toolTimeoutSeconds) {
        this.ragService = ragService;
        this.objectMapper = objectMapper;
        this.restClient = RestClient.create();
        this.bizUrl = bizUrl;
        this.internalToken = internalToken;
        this.toolTimeoutSeconds = toolTimeoutSeconds;
    }

    public record ToolExecResult(ToolCallRecord record, List<CitationItem> citations, TicketDTO ticket, List<TicketDTO> ticketList) {}

    public ToolExecResult execute(String callId,
                                  String toolName,
                                  Map<String, Object> args,
                                  UserPrincipal user,
                                  AiPermSummaryDTO perms,
                                  Long sessionId,
                                  String traceId) {
        long start = System.currentTimeMillis();
        String argsSummary = summarize(args);

        // Secondary permission check strictly enforced before execution
        if (!user.isAdmin() && (perms.allowedTools() == null || !perms.allowedTools().contains(toolName))) {
            int cost = (int) (System.currentTimeMillis() - start);
            return new ToolExecResult(
                    new ToolCallRecord(callId, toolName, args, argsSummary, "DENIED",
                            "当前角色无权调用工具: " + toolName, cost),
                    List.of(), null, List.of());
        }

        try {
            CompletableFuture<ToolExecResult> future = CompletableFuture.supplyAsync(() -> {
                TraceIdHolder.set(traceId);
                try {
                    return doExecute(callId, toolName, args, argsSummary, user, perms, sessionId, start, traceId);
                } finally {
                    TraceIdHolder.clear();
                }
            });
            return future.get(toolTimeoutSeconds, TimeUnit.SECONDS);
        } catch (TimeoutException te) {
            int cost = (int) (System.currentTimeMillis() - start);
            return new ToolExecResult(
                    new ToolCallRecord(callId, toolName, args, argsSummary, "TIMEOUT",
                            "工具执行超过 " + toolTimeoutSeconds + " 秒限制", cost),
                    List.of(), null, List.of());
        } catch (Exception ex) {
            int cost = (int) (System.currentTimeMillis() - start);
            String msg = ex.getCause() != null ? ex.getCause().getMessage() : ex.getMessage();
            return new ToolExecResult(
                    new ToolCallRecord(callId, toolName, args, argsSummary, "ERROR",
                            msg == null ? "工具调用异常" : msg, cost),
                    List.of(), null, List.of());
        }
    }

    private ToolExecResult doExecute(String callId, String toolName, Map<String, Object> args, String argsSummary,
                                     UserPrincipal user, AiPermSummaryDTO perms, Long sessionId, long start, String traceId) {
        return switch (toolName) {
            case ToolConstants.SEARCH_KNOWLEDGE_BASE -> {
                String query = Objects.toString(args.get("query"), "");
                Long kbId = parseLong(args.get("kbId"));
                Integer topK = parseInt(args.get("topK"));
                RagSearchResult res = ragService.search(query, perms.allowedKbIds(), kbId, topK);
                int cost = (int) (System.currentTimeMillis() - start);
                if (res.denied()) {
                    yield new ToolExecResult(
                            new ToolCallRecord(callId, toolName, args, argsSummary, "DENIED", res.deniedMessage(), cost),
                            List.of(), null, List.of());
                }
                String summary = res.citations().isEmpty()
                        ? "未命中达到阈值的知识切片"
                        : "命中 " + res.citations().size() + " 条切片（最高相关度 " + res.citations().get(0).score() + "）";
                yield new ToolExecResult(
                        new ToolCallRecord(callId, toolName, args, argsSummary, "SUCCESS", summary, cost),
                        res.citations(), null, List.of());
            }
            case ToolConstants.CREATE_TICKET -> {
                CreateTicketCmd cmd = new CreateTicketCmd(
                        Objects.toString(args.get("title"), "用户咨询转工单"),
                        Objects.toString(args.get("description"), "由 AI 对话自动创建"),
                        Objects.toString(args.get("category"), "IT_SUPPORT"),
                        Objects.toString(args.get("priority"), "MEDIUM"),
                        sessionId,
                        "AGENT"
                );
                R<TicketDTO> resp = restClient.post()
                        .uri(bizUrl + "/internal/tickets")
                        .headers(h -> applyHeaders(h, user, traceId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(cmd)
                        .retrieve()
                        .body(new ParameterizedTypeReference<>() {});
                TicketDTO ticket = resp == null ? null : resp.data();
                int cost = (int) (System.currentTimeMillis() - start);
                if (ticket == null) throw new IllegalStateException("工单服务返回为空");
                yield new ToolExecResult(
                        new ToolCallRecord(callId, toolName, args, argsSummary, "SUCCESS",
                                "已创建工单 " + ticket.ticketNo() + "（" + ticket.title() + "）", cost),
                        List.of(), ticket, List.of());
            }
            case ToolConstants.QUERY_TICKET_STATUS -> {
                String ticketNo = Objects.toString(args.get("ticketNo"), "").trim();
                R<TicketDTO> resp = restClient.get()
                        .uri(bizUrl + "/internal/tickets/{no}", ticketNo)
                        .headers(h -> applyHeaders(h, user, traceId))
                        .retrieve()
                        .body(new ParameterizedTypeReference<>() {});
                TicketDTO ticket = resp == null ? null : resp.data();
                int cost = (int) (System.currentTimeMillis() - start);
                if (ticket == null) throw new IllegalStateException("未查到工单 " + ticketNo);
                String summary = ticket.ticketNo() + " 状态: " + ticket.status() +
                        (ticket.assigneeName() == null || ticket.assigneeName().isBlank() ? "（待指派）" : "，处理人: " + ticket.assigneeName());
                yield new ToolExecResult(
                        new ToolCallRecord(callId, toolName, args, argsSummary, "SUCCESS", summary, cost),
                        List.of(), ticket, List.of());
            }
            case ToolConstants.LIST_MY_TICKETS -> {
                String status = Objects.toString(args.get("status"), "");
                int pageNum = Optional.ofNullable(parseInt(args.get("pageNum"))).orElse(1);
                int pageSize = Optional.ofNullable(parseInt(args.get("pageSize"))).orElse(10);
                R<PageResult<TicketDTO>> resp = restClient.get()
                        .uri(bizUrl + "/internal/tickets/mine?status={s}&pageNum={p}&pageSize={sz}", status, pageNum, pageSize)
                        .headers(h -> applyHeaders(h, user, traceId))
                        .retrieve()
                        .body(new ParameterizedTypeReference<>() {});
                List<TicketDTO> list = (resp != null && resp.data() != null) ? resp.data().records() : List.of();
                int cost = (int) (System.currentTimeMillis() - start);
                yield new ToolExecResult(
                        new ToolCallRecord(callId, toolName, args, argsSummary, "SUCCESS", "共查询到 " + list.size() + " 条工单", cost),
                        List.of(), null, list);
            }
            case ToolConstants.ASSIGN_TICKET -> {
                AssignTicketCmd cmd = new AssignTicketCmd(
                        Objects.toString(args.get("ticketNo"), "").trim(),
                        Optional.ofNullable(parseLong(args.get("assigneeId"))).orElse(2L),
                        Objects.toString(args.get("assigneeName"), ""),
                        Objects.toString(args.get("reason"), "Agent 自动指派")
                );
                R<TicketDTO> resp = restClient.put()
                        .uri(bizUrl + "/internal/tickets/assign")
                        .headers(h -> applyHeaders(h, user, traceId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(cmd)
                        .retrieve()
                        .body(new ParameterizedTypeReference<>() {});
                TicketDTO ticket = resp == null ? null : resp.data();
                int cost = (int) (System.currentTimeMillis() - start);
                if (ticket == null) throw new IllegalStateException("指派失败");
                yield new ToolExecResult(
                        new ToolCallRecord(callId, toolName, args, argsSummary, "SUCCESS",
                                "已将 " + ticket.ticketNo() + " 指派给 " + ticket.assigneeName(), cost),
                        List.of(), ticket, List.of());
            }
            default -> throw new IllegalArgumentException("未知工具: " + toolName);
        };
    }

    private void applyHeaders(org.springframework.http.HttpHeaders h, UserPrincipal user, String traceId) {
        h.set(SecurityConstants.HEADER_INTERNAL_TOKEN, internalToken);
        h.set(SecurityConstants.HEADER_TRACE_ID, traceId == null ? "" : traceId);
        h.set(SecurityConstants.HEADER_USER_ID, String.valueOf(user.userId()));
        h.set(SecurityConstants.HEADER_USERNAME, URLEncoder.encode(Objects.toString(user.username(), ""), StandardCharsets.UTF_8));
        h.set(SecurityConstants.HEADER_NICKNAME, URLEncoder.encode(Objects.toString(user.nickname(), ""), StandardCharsets.UTF_8));
        h.set(SecurityConstants.HEADER_ROLE_IDS, user.roleIdsHeader());
        h.set(SecurityConstants.HEADER_ROLE_CODES, user.roleCodesHeader());
    }

    private String summarize(Map<String, Object> args) {
        try {
            String json = objectMapper.writeValueAsString(args);
            return json.length() > 180 ? json.substring(0, 180) + "..." : json;
        } catch (Exception e) {
            return "{}";
        }
    }

    private Long parseLong(Object o) {
        if (o == null || o.toString().isBlank()) return null;
        try {
            return Long.parseLong(o.toString().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Integer parseInt(Object o) {
        if (o == null || o.toString().isBlank()) return null;
        try {
            return Integer.parseInt(o.toString().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
