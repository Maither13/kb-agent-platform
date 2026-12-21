package com.kbplatform.ai.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kbplatform.ai.model.AiModels.*;
import com.kbplatform.common.constant.ToolConstants;
import com.kbplatform.common.dto.SharedDtos.AiPermSummaryDTO;
import com.kbplatform.common.dto.SharedDtos.ModelConfigDTO;
import com.kbplatform.common.dto.SharedDtos.TicketDTO;
import com.kbplatform.common.security.UserPrincipal;
import com.kbplatform.common.util.SnowflakeId;
import com.kbplatform.common.util.TraceIdHolder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class AgentOrchestrator {
    private static final Logger log = LoggerFactory.getLogger(AgentOrchestrator.class);
    private static final Pattern TICKET_NO_PATTERN = Pattern.compile("(TK\\d{8,14})", Pattern.CASE_INSENSITIVE);

    private final JdbcTemplate jdbcTemplate;
    private final ModelRouterService modelRouter;
    private final AgentToolExecutor toolExecutor;
    private final ObjectMapper objectMapper;
    private final int maxSteps;
    private final int repeatLimit;

    public AgentOrchestrator(
            JdbcTemplate jdbcTemplate,
            ModelRouterService modelRouter,
            AgentToolExecutor toolExecutor,
            ObjectMapper objectMapper,
            @Value("${app.ai.agent.max-steps:5}") int maxSteps,
            @Value("${app.ai.agent.repeat-limit:2}") int repeatLimit) {
        this.jdbcTemplate = jdbcTemplate;
        this.modelRouter = modelRouter;
        this.toolExecutor = toolExecutor;
        this.objectMapper = objectMapper;
        this.maxSteps = maxSteps;
        this.repeatLimit = repeatLimit;
    }

    public SseEmitter streamChat(ChatReq req, UserPrincipal user, String traceId) {
        SseEmitter emitter = new SseEmitter(120_000L);
        CompletableFuture.runAsync(() -> {
            TraceIdHolder.set(traceId);
            long start = System.currentTimeMillis();
            Long sessionId = ensureSession(req.sessionId(), req.kbId(), req.question(), user);
            Long assistantMsgId = SnowflakeId.nextId();
            String question = req.question().trim();
            ModelConfigDTO model = modelRouter.resolveActiveChatModel();
            List<ToolCallRecord> toolRecords = new ArrayList<>();
            List<CitationItem> citations = new ArrayList<>();
            StringBuilder answerBuf = new StringBuilder();
            String callStatus = "SUCCESS";
            String errorMsg = null;
            int promptTokens = 0;
            int completionTokens = 0;
            int ttftMs = 0;
            boolean isRefused = false;
            String usedModel = model.modelName();
            String usedProvider = model.provider();

            try {
                // Persist user message first
                insertMessage(SnowflakeId.nextId(), sessionId, user.userId(), "user", question, "[]", "[]", null, traceId, 0, 0);

                // 1) meta event
                sendEvent(emitter, "meta", Map.of(
                        "sessionId", String.valueOf(sessionId),
                        "messageId", String.valueOf(assistantMsgId),
                        "traceId", traceId,
                        "modelName", model.modelName(),
                        "provider", model.provider()
                ));

                // 2) Load authorized KB & Tool whitelist for current user roles
                AiPermSummaryDTO perms = modelRouter.loadAiPerms(user);

                // 3) Plan tool calls (ReAct-style step list bounded by maxSteps & repeatLimit)
                List<ToolIntent> intents = planIntents(question, req.kbId());
                Map<String, Integer> callSignatureCounts = new HashMap<>();
                TicketDTO createdOrQueriedTicket = null;
                List<TicketDTO> myTickets = List.of();
                boolean hadActionTool = false;

                int step = 0;
                for (ToolIntent intent : intents) {
                    if (++step > maxSteps) {
                        callStatus = "ERROR";
                        errorMsg = "超过单轮最大工具调用步数(" + maxSteps + ")";
                        sendEvent(emitter, "error", Map.of("code", 422, "message", errorMsg));
                        break;
                    }
                    String signature = intent.toolName() + ":" + objectMapper.writeValueAsString(intent.args());
                    int count = callSignatureCounts.merge(signature, 1, Integer::sum);
                    if (count > repeatLimit) {
                        callStatus = "ERROR";
                        errorMsg = "检测到重复工具调用，已安全终止";
                        sendEvent(emitter, "error", Map.of("code", 422, "message", errorMsg));
                        break;
                    }

                    String callId = "call_" + step + "_" + UUID.randomUUID().toString().substring(0, 6);
                    sendEvent(emitter, "tool_start", Map.of(
                            "callId", callId,
                            "toolName", intent.toolName(),
                            "argsSummary", truncate(objectMapper.writeValueAsString(intent.args()), 180)
                    ));

                    AgentToolExecutor.ToolExecResult exec = toolExecutor.execute(
                            callId, intent.toolName(), intent.args(), user, perms, sessionId, traceId);
                    toolRecords.add(exec.record());

                    sendEvent(emitter, "tool_end", Map.of(
                            "callId", callId,
                            "toolName", intent.toolName(),
                            "status", exec.record().status(),
                            "resultSummary", exec.record().resultSummary(),
                            "durationMs", exec.record().durationMs()
                    ));

                    if ("DENIED".equals(exec.record().status())) {
                        callStatus = "DENIED";
                    }
                    if (!exec.citations().isEmpty()) {
                        citations = exec.citations();
                        sendEvent(emitter, "citation", Map.of("citations", citations));
                    }
                    if (exec.ticket() != null) {
                        createdOrQueriedTicket = exec.ticket();
                        hadActionTool = true;
                    }
                    if (!exec.ticketList().isEmpty()) {
                        myTickets = exec.ticketList();
                        hadActionTool = true;
                    }
                    if (ToolConstants.CREATE_TICKET.equals(intent.toolName())
                            || ToolConstants.QUERY_TICKET_STATUS.equals(intent.toolName())
                            || ToolConstants.LIST_MY_TICKETS.equals(intent.toolName())
                            || ToolConstants.ASSIGN_TICKET.equals(intent.toolName())) {
                        hadActionTool = true;
                    }
                }

                // 4) Build grounded answer & prompt
                isRefused = citations.isEmpty() && !hadActionTool;
                String fallbackAnswer = composeGroundedAnswer(question, citations, toolRecords, createdOrQueriedTicket, myTickets, isRefused);
                String systemPrompt = buildSystemPrompt();
                String userPrompt = buildUserPrompt(question, citations, toolRecords);

                // 5) Stream LLM deltas
                StreamOutcome outcome = modelRouter.streamAnswer(model, systemPrompt, userPrompt, citations, fallbackAnswer, delta -> {
                    answerBuf.append(delta);
                    try {
                        sendEvent(emitter, "delta", Map.of("content", delta));
                    } catch (IOException ioEx) {
                        throw new RuntimeException("Client disconnected", ioEx);
                    }
                });
                promptTokens = outcome.promptTokens();
                completionTokens = outcome.completionTokens();
                ttftMs = outcome.ttftMs();
                usedModel = outcome.usedModel();
                usedProvider = outcome.usedProvider();

                // 6) Persist assistant message + session counters
                String citationsJson = objectMapper.writeValueAsString(citations);
                String toolsJson = objectMapper.writeValueAsString(toolRecords);
                insertMessage(assistantMsgId, sessionId, user.userId(), "assistant", answerBuf.toString(),
                        citationsJson, toolsJson, usedModel, traceId, promptTokens, completionTokens);
                jdbcTemplate.update("UPDATE ai_session SET message_count = message_count + 2, last_message_at = CURRENT_TIMESTAMP WHERE id = ?", sessionId);

                int totalMs = (int) (System.currentTimeMillis() - start);
                sendEvent(emitter, "done", Map.of(
                        "sessionId", String.valueOf(sessionId),
                        "messageId", String.valueOf(assistantMsgId),
                        "modelName", usedModel,
                        "provider", usedProvider,
                        "promptTokens", promptTokens,
                        "completionTokens", completionTokens,
                        "ttftMs", ttftMs,
                        "totalMs", totalMs,
                        "hitChunkCount", citations.size(),
                        "isRefused", isRefused
                ));
                emitter.complete();
            } catch (Exception ex) {
                log.warn("SSE stream terminated traceId={} err={}", traceId, ex.getMessage());
                if ("SUCCESS".equals(callStatus)) callStatus = "ERROR";
                errorMsg = truncate(ex.getMessage(), 480);
                try {
                    sendEvent(emitter, "error", Map.of("code", 500, "message", errorMsg == null ? "生成异常" : errorMsg));
                    emitter.complete();
                } catch (Exception ignored) {
                    emitter.completeWithError(ex);
                }
            } finally {
                int totalMs = (int) (System.currentTimeMillis() - start);
                saveCallLog(traceId, user, sessionId, usedProvider, usedModel, question,
                        citations, isRefused, toolRecords, promptTokens, completionTokens,
                        ttftMs, totalMs, callStatus, errorMsg);
                TraceIdHolder.clear();
            }
        });
        return emitter;
    }

    private List<ToolIntent> planIntents(String question, Long kbId) {
        List<ToolIntent> list = new ArrayList<>();
        String q = question.toLowerCase(Locale.ROOT);
        Matcher ticketMatcher = TICKET_NO_PATTERN.matcher(question);
        String ticketNo = ticketMatcher.find() ? ticketMatcher.group(1).toUpperCase(Locale.ROOT) : null;

        boolean wantAssign = ticketNo != null && (q.contains("指派") || q.contains("分配") || q.contains("转给") || q.contains("交给"));
        boolean wantQueryTicket = ticketNo != null && !wantAssign;
        boolean wantCreate = containsAny(question, "提个工单", "创建工单", "建工单", "提交工单", "发起工单", "帮我提单", "报修", "转人工", "开个工单");
        boolean wantListMine = containsAny(question, "我的工单", "工单列表", "未完成工单", "历史工单", "查一下我的单");

        if (wantAssign) {
            long assigneeId = question.contains("管理员") ? 1L : 2L;
            list.add(new ToolIntent(ToolConstants.ASSIGN_TICKET, Map.of(
                    "ticketNo", ticketNo,
                    "assigneeId", assigneeId,
                    "reason", "来自对话指派请求"
            )));
            return list;
        }
        if (wantQueryTicket) {
            list.add(new ToolIntent(ToolConstants.QUERY_TICKET_STATUS, Map.of("ticketNo", ticketNo)));
            return list;
        }
        if (wantListMine) {
            list.add(new ToolIntent(ToolConstants.LIST_MY_TICKETS, Map.of("pageNum", 1, "pageSize", 10)));
            return list;
        }
        if (wantCreate) {
            // Try knowledge retrieval first if query has concrete question context, then create ticket
            String category = containsAny(question, "报销", "财务", "发票") ? "FINANCE"
                    : containsAny(question, "请假", "年假", "考勤", "人事") ? "HR"
                    : containsAny(question, "权限", "账号", "vpn", "VPN", "密码") ? "IT_ACCESS" : "IT_SUPPORT";
            String priority = containsAny(question, "紧急", "加急", "P0", "故障", "宕机") ? "HIGH" : "MEDIUM";
            String title = question.replaceAll("^(请|麻烦|帮我|我想|帮忙)", "").trim();
            if (title.length() > 48) title = title.substring(0, 48);
            if (title.isBlank()) title = "员工在线咨询工单";
            list.add(new ToolIntent(ToolConstants.CREATE_TICKET, Map.of(
                    "title", title,
                    "category", category,
                    "priority", priority,
                    "description", question
            )));
            return list;
        }

        // Default: RAG knowledge base search
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("query", question);
        if (kbId != null) args.put("kbId", kbId);
        args.put("topK", 5);
        list.add(new ToolIntent(ToolConstants.SEARCH_KNOWLEDGE_BASE, args));
        return list;
    }

    private String composeGroundedAnswer(String question,
                                         List<CitationItem> citations,
                                         List<ToolCallRecord> tools,
                                         TicketDTO ticket,
                                         List<TicketDTO> myTickets,
                                         boolean isRefused) {
        if (!tools.isEmpty()) {
            ToolCallRecord last = tools.get(tools.size() - 1);
            if ("DENIED".equals(last.status())) {
                return "当前账号角色无权执行该操作（" + last.resultSummary() + "）。如需申请对应权限，请联系系统管理员或提交权限审批工单。";
            }
            if ("ERROR".equals(last.status()) || "TIMEOUT".equals(last.status())) {
                return "工具执行遇到异常：" + last.resultSummary() + "。建议稍后重试或转人工客服处理。";
            }
        }
        if (ticket != null) {
            boolean justCreated = tools.stream().anyMatch(t -> ToolConstants.CREATE_TICKET.equals(t.toolName()) && "SUCCESS".equals(t.status()));
            boolean assigned = tools.stream().anyMatch(t -> ToolConstants.ASSIGN_TICKET.equals(t.toolName()) && "SUCCESS".equals(t.status()));
            if (justCreated) {
                return String.format(
                        "已为您自动创建业务工单：\n- **工单编号**：%s\n- **标题**：%s\n- **分类 / 优先级**：%s / %s\n- **当前状态**：%s\n\n您可以在「我的工单」页面跟踪处理进展，或直接发送“查询 %s 状态”。",
                        ticket.ticketNo(), ticket.title(), ticket.category(), ticket.priority(), ticket.status(), ticket.ticketNo());
            }
            if (assigned) {
                return String.format(
                        "已完成工单指派：\n- **工单编号**：%s\n- **新处理人**：%s\n- **当前状态**：%s",
                        ticket.ticketNo(), ticket.assigneeName(), ticket.status());
            }
            return String.format(
                    "查询到工单 **%s** 的最新信息：\n- **标题**：%s\n- **状态**：%s\n- **分类 / 优先级**：%s / %s\n- **处理人**：%s\n- **更新时间**：%s",
                    ticket.ticketNo(), ticket.title(), ticket.status(), ticket.category(), ticket.priority(),
                    ticket.assigneeName() == null || ticket.assigneeName().isBlank() ? "待指派" : ticket.assigneeName(),
                    ticket.updatedAt());
        }
        if (!myTickets.isEmpty()) {
            StringBuilder sb = new StringBuilder("您当前共有 **").append(myTickets.size()).append("** 条相关工单：\n");
            for (TicketDTO t : myTickets) {
                sb.append("- **").append(t.ticketNo()).append("**｜").append(t.title())
                        .append("（状态：").append(t.status()).append("，优先级：").append(t.priority()).append("）\n");
            }
            return sb.toString();
        }
        if (isRefused || citations.isEmpty()) {
            return "抱歉，在您当前有权限访问的知识库中未检索到足够可靠的答案，为避免误导暂不臆测回复。\n\n您可以：\n1. 换个更具体的关键词重试；\n2. 直接回复“**帮我提个工单：" + truncate(question, 24) + "**”，我将自动为您创建人工处理工单。";
        }

        StringBuilder sb = new StringBuilder();
        sb.append("根据企业知识库检索结果，为您整理如下：\n\n");
        for (int i = 0; i < Math.min(3, citations.size()); i++) {
            CitationItem c = citations.get(i);
            sb.append(i + 1).append(". ");
            if (c.heading() != null && !c.heading().isBlank()) {
                sb.append("**").append(c.heading()).append("**：");
            }
            sb.append(c.snippet()).append(" [").append(c.index()).append("]\n");
        }
        sb.append("\n如需进一步办理或人工跟进，可以直接说“帮我提个工单”。");
        return sb.toString();
    }

    private String buildSystemPrompt() {
        List<String> prompts = jdbcTemplate.queryForList(
                "SELECT content FROM ai_prompt_template WHERE template_key = 'rag_assistant' AND is_active = 1 LIMIT 1",
                String.class);
        if (!prompts.isEmpty()) return prompts.get(0);
        return "你是企业智能知识库与工单助手。严格基于提供的知识切片和工具返回回答，使用 [1]、[2] 标注引用来源；没有命中依据时明确告知未找到并引导用户转人工工单，严禁编造。";
    }

    private String buildUserPrompt(String question, List<CitationItem> citations, List<ToolCallRecord> tools) {
        StringBuilder sb = new StringBuilder("用户问题：").append(question).append("\n\n");
        if (!citations.isEmpty()) {
            sb.append("【知识库检索切片】\n");
            for (CitationItem c : citations) {
                sb.append("[").append(c.index()).append("] ").append(c.docName())
                        .append(" (p").append(c.pageNo()).append(", score=").append(c.score()).append("): ")
                        .append(c.snippet()).append("\n");
            }
            sb.append("\n");
        }
        if (!tools.isEmpty()) {
            sb.append("【工具执行结果】\n");
            for (ToolCallRecord t : tools) {
                sb.append("- ").append(t.toolName()).append(" [").append(t.status()).append("]: ")
                        .append(t.resultSummary()).append("\n");
            }
        }
        return sb.toString();
    }

    private Long ensureSession(Long sessionId, Long kbId, String question, UserPrincipal user) {
        if (sessionId != null && sessionId > 0) {
            Integer exists = jdbcTemplate.queryForObject(
                    "SELECT COUNT(1) FROM ai_session WHERE id = ? AND user_id = ?", Integer.class, sessionId, user.userId());
            if (exists != null && exists > 0) return sessionId;
        }
        long id = SnowflakeId.nextId();
        String title = truncate(question.trim(), 28);
        jdbcTemplate.update(
                "INSERT INTO ai_session (id, user_id, title, kb_id, message_count) VALUES (?, ?, ?, ?, 0)",
                id, user.userId(), title, kbId);
        return id;
    }

    private void insertMessage(Long id, Long sessionId, Long userId, String role, String content,
                               String citationsJson, String toolCallsJson, String modelName, String traceId,
                               int promptTokens, int completionTokens) {
        jdbcTemplate.update("""
                INSERT INTO ai_message
                (id, session_id, user_id, role, content, citations_json, tool_calls_json, model_name, trace_id, prompt_tokens, completion_tokens)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, sessionId, userId, role, content, citationsJson, toolCallsJson, modelName, traceId, promptTokens, completionTokens);
    }

    private void saveCallLog(String traceId, UserPrincipal user, Long sessionId, String provider, String modelName,
                             String question, List<CitationItem> citations, boolean isRefused,
                             List<ToolCallRecord> tools, int promptTokens, int completionTokens,
                             int ttftMs, int totalMs, String status, String errorMsg) {
        try {
            String hitIds = String.join(",", citations.stream().map(CitationItem::chunkId).toList());
            String toolsJson = objectMapper.writeValueAsString(tools);
            jdbcTemplate.update("""
                    INSERT INTO ai_call_log
                    (id, trace_id, user_id, username, session_id, provider, model_name, question_summary,
                     hit_chunk_ids, hit_chunk_count, is_refused, tool_calls_json, prompt_tokens,
                     completion_tokens, ttft_ms, total_ms, status, error_msg)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, SnowflakeId.nextId(), traceId, user.userId(), user.username(), sessionId,
                    provider, modelName, truncate(question, 260),
                    truncate(hitIds, 480), citations.size(), isRefused ? 1 : 0, toolsJson,
                    promptTokens, completionTokens, ttftMs, totalMs, status, truncate(errorMsg, 480));
        } catch (Exception ex) {
            log.warn("Failed saving ai_call_log: {}", ex.getMessage());
        }
    }

    private void sendEvent(SseEmitter emitter, String eventName, Object data) throws IOException {
        String json = objectMapper.writeValueAsString(data);
        emitter.send(SseEmitter.event().name(eventName).data(json));
    }

    private boolean containsAny(String text, String... keywords) {
        for (String kw : keywords) {
            if (text.contains(kw)) return true;
        }
        return false;
    }

    private String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max);
    }
}
