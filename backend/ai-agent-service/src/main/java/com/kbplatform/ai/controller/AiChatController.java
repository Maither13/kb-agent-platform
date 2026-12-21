package com.kbplatform.ai.controller;

import com.kbplatform.ai.model.AiModels.ChatReq;
import com.kbplatform.ai.model.AiModels.FeedbackReq;
import com.kbplatform.ai.service.AgentOrchestrator;
import com.kbplatform.common.api.ErrorCode;
import com.kbplatform.common.api.R;
import com.kbplatform.common.exception.BizException;
import com.kbplatform.common.security.UserContext;
import com.kbplatform.common.security.UserPrincipal;
import com.kbplatform.common.util.SnowflakeId;
import com.kbplatform.common.util.TraceIdHolder;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.*;

@RestController
@RequestMapping("/api/ai")
public class AiChatController {
    private final AgentOrchestrator orchestrator;
    private final JdbcTemplate jdbcTemplate;

    public AiChatController(AgentOrchestrator orchestrator, JdbcTemplate jdbcTemplate) {
        this.orchestrator = orchestrator;
        this.jdbcTemplate = jdbcTemplate;
    }

    @PostMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE + ";charset=UTF-8")
    public SseEmitter chatStream(@RequestBody ChatReq req, HttpServletResponse response) {
        UserPrincipal user = UserContext.require();
        if (req.question() == null || req.question().isBlank()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "提问内容不能为空");
        }
        response.setHeader("Cache-Control", "no-cache, no-transform");
        response.setHeader("X-Accel-Buffering", "no");
        return orchestrator.streamChat(req, user, TraceIdHolder.getOrCreate());
    }

    @GetMapping("/sessions")
    public R<List<Map<String, Object>>> sessions() {
        UserPrincipal user = UserContext.require();
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT id, title, kb_id, message_count, last_message_at, created_at
                FROM ai_session WHERE user_id = ?
                ORDER BY last_message_at DESC, id DESC LIMIT 50
                """, user.userId());
        return R.ok(rows.stream().map(r -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", String.valueOf(r.get("id")));
            m.put("title", r.get("title"));
            m.put("kbId", r.get("kb_id") == null ? null : String.valueOf(r.get("kb_id")));
            m.put("messageCount", r.get("message_count"));
            m.put("lastMessageAt", String.valueOf(r.get("last_message_at")));
            m.put("createdAt", String.valueOf(r.get("created_at")));
            return m;
        }).toList());
    }

    @GetMapping("/sessions/{sessionId}/messages")
    public R<List<Map<String, Object>>> messages(@PathVariable Long sessionId) {
        UserPrincipal user = UserContext.require();
        Integer own = jdbcTemplate.queryForObject(
                "SELECT COUNT(1) FROM ai_session WHERE id = ? AND user_id = ?", Integer.class, sessionId, user.userId());
        if ((own == null || own == 0) && !user.isAdmin()) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权访问该会话");
        }
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT m.id, m.session_id, m.role, m.content, m.citations_json, m.tool_calls_json,
                       m.model_name, m.trace_id, m.prompt_tokens, m.completion_tokens, m.created_at,
                       f.rating AS user_rating
                FROM ai_message m
                LEFT JOIN ai_feedback f ON f.message_id = m.id AND f.user_id = ?
                WHERE m.session_id = ?
                ORDER BY m.created_at ASC, m.id ASC
                """, user.userId(), sessionId);
        return R.ok(rows.stream().map(r -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", String.valueOf(r.get("id")));
            m.put("sessionId", String.valueOf(r.get("session_id")));
            m.put("role", r.get("role"));
            m.put("content", r.get("content"));
            m.put("citationsJson", Objects.toString(r.get("citations_json"), "[]"));
            m.put("toolCallsJson", Objects.toString(r.get("tool_calls_json"), "[]"));
            m.put("modelName", Objects.toString(r.get("model_name"), ""));
            m.put("traceId", Objects.toString(r.get("trace_id"), ""));
            m.put("promptTokens", r.get("prompt_tokens"));
            m.put("completionTokens", r.get("completion_tokens"));
            m.put("userRating", r.get("user_rating"));
            m.put("createdAt", String.valueOf(r.get("created_at")));
            return m;
        }).toList());
    }

    @DeleteMapping("/sessions/{sessionId}")
    public R<Void> deleteSession(@PathVariable Long sessionId) {
        UserPrincipal user = UserContext.require();
        jdbcTemplate.update("DELETE FROM ai_feedback WHERE session_id = ? AND user_id = ?", sessionId, user.userId());
        jdbcTemplate.update("DELETE FROM ai_message WHERE session_id = ? AND user_id = ?", sessionId, user.userId());
        jdbcTemplate.update("DELETE FROM ai_session WHERE id = ? AND user_id = ?", sessionId, user.userId());
        return R.ok();
    }

    @PostMapping("/feedback")
    public R<Void> feedback(@RequestBody FeedbackReq req) {
        UserPrincipal user = UserContext.require();
        if (req.messageId() == null || (req.rating() != 1 && req.rating() != -1)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "反馈参数不正确（rating 需为 1 或 -1）");
        }
        Long sessionId = req.sessionId();
        if (sessionId == null) {
            sessionId = jdbcTemplate.queryForObject("SELECT session_id FROM ai_message WHERE id = ?", Long.class, req.messageId());
        }
        int updated = jdbcTemplate.update(
                "UPDATE ai_feedback SET rating = ?, comment = ? WHERE message_id = ? AND user_id = ?",
                req.rating(), req.comment(), req.messageId(), user.userId());
        if (updated == 0) {
            jdbcTemplate.update(
                    "INSERT INTO ai_feedback (id, message_id, session_id, user_id, rating, comment) VALUES (?, ?, ?, ?, ?, ?)",
                    SnowflakeId.nextId(), req.messageId(), sessionId, user.userId(), req.rating(), req.comment());
        }
        return R.ok();
    }
}
