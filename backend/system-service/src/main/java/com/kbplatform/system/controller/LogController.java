package com.kbplatform.system.controller;

import com.kbplatform.common.api.PageResult;
import com.kbplatform.common.api.R;
import com.kbplatform.common.security.UserContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/system/logs")
public class LogController {
    private final JdbcTemplate jdbcTemplate;

    public LogController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/oper")
    public R<PageResult<Map<String, Object>>> operLogs(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String traceId,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "20") int pageSize) {
        UserContext.require();
        int offset = Math.max(0, (pageNum - 1) * pageSize);
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> params = new ArrayList<>();
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (module LIKE ? OR action LIKE ? OR username LIKE ?) ");
            String kw = "%" + keyword.trim() + "%";
            params.add(kw);
            params.add(kw);
            params.add(kw);
        }
        if (traceId != null && !traceId.isBlank()) {
            where.append(" AND trace_id = ? ");
            params.add(traceId.trim());
        }
        Long total = jdbcTemplate.queryForObject("SELECT COUNT(1) FROM sys_oper_log" + where, Long.class, params.toArray());
        params.add(pageSize);
        params.add(offset);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, trace_id, user_id, username, module, action, http_method, request_uri, request_params, status, error_msg, duration_ms, created_at FROM sys_oper_log"
                        + where + " ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?", params.toArray());
        List<Map<String, Object>> records = rows.stream().map(r -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", String.valueOf(r.get("id")));
            m.put("traceId", Objects.toString(r.get("trace_id"), ""));
            m.put("username", Objects.toString(r.get("username"), ""));
            m.put("module", r.get("module"));
            m.put("action", r.get("action"));
            m.put("httpMethod", Objects.toString(r.get("http_method"), ""));
            m.put("requestUri", Objects.toString(r.get("request_uri"), ""));
            m.put("requestParams", Objects.toString(r.get("request_params"), ""));
            m.put("status", r.get("status"));
            m.put("errorMsg", Objects.toString(r.get("error_msg"), ""));
            m.put("durationMs", r.get("duration_ms"));
            m.put("createdAt", String.valueOf(r.get("created_at")));
            return m;
        }).toList();
        return R.ok(PageResult.of(total == null ? 0 : total, pageNum, pageSize, records));
    }

    @GetMapping("/ai-calls")
    public R<PageResult<Map<String, Object>>> aiCallLogs(
            @RequestParam(required = false) String traceId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "20") int pageSize) {
        UserContext.require();
        int offset = Math.max(0, (pageNum - 1) * pageSize);
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> params = new ArrayList<>();
        if (traceId != null && !traceId.isBlank()) {
            where.append(" AND trace_id LIKE ? ");
            params.add("%" + traceId.trim() + "%");
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ? ");
            params.add(status.trim());
        }
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (question_summary LIKE ? OR model_name LIKE ? OR username LIKE ?) ");
            String kw = "%" + keyword.trim() + "%";
            params.add(kw);
            params.add(kw);
            params.add(kw);
        }
        Long total = jdbcTemplate.queryForObject("SELECT COUNT(1) FROM ai_call_log" + where, Long.class, params.toArray());
        params.add(pageSize);
        params.add(offset);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT id, trace_id, user_id, username, session_id, provider, model_name, question_summary,
                       hit_chunk_ids, hit_chunk_count, is_refused, tool_calls_json, prompt_tokens,
                       completion_tokens, ttft_ms, total_ms, status, error_msg, created_at
                FROM ai_call_log
                """ + where + " ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?", params.toArray());
        List<Map<String, Object>> records = rows.stream().map(this::mapAiCall).toList();
        return R.ok(PageResult.of(total == null ? 0 : total, pageNum, pageSize, records));
    }

    @GetMapping("/ai-calls/{traceId}")
    public R<Map<String, Object>> aiCallDetail(@PathVariable String traceId) {
        UserContext.require();
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT id, trace_id, user_id, username, session_id, provider, model_name, question_summary,
                       hit_chunk_ids, hit_chunk_count, is_refused, tool_calls_json, prompt_tokens,
                       completion_tokens, ttft_ms, total_ms, status, error_msg, created_at
                FROM ai_call_log WHERE trace_id = ? ORDER BY id DESC LIMIT 1
                """, traceId);
        if (rows.isEmpty()) return R.ok(null);
        return R.ok(mapAiCall(rows.get(0)));
    }

    private Map<String, Object> mapAiCall(Map<String, Object> r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", String.valueOf(r.get("id")));
        m.put("traceId", r.get("trace_id"));
        m.put("userId", String.valueOf(r.get("user_id")));
        m.put("username", r.get("username"));
        m.put("sessionId", r.get("session_id") == null ? null : String.valueOf(r.get("session_id")));
        m.put("provider", r.get("provider"));
        m.put("modelName", r.get("model_name"));
        m.put("questionSummary", r.get("question_summary"));
        m.put("hitChunkIds", Objects.toString(r.get("hit_chunk_ids"), ""));
        m.put("hitChunkCount", r.get("hit_chunk_count"));
        m.put("isRefused", r.get("is_refused"));
        m.put("toolCallsJson", Objects.toString(r.get("tool_calls_json"), "[]"));
        m.put("promptTokens", r.get("prompt_tokens"));
        m.put("completionTokens", r.get("completion_tokens"));
        m.put("ttftMs", r.get("ttft_ms"));
        m.put("totalMs", r.get("total_ms"));
        m.put("status", r.get("status"));
        m.put("errorMsg", Objects.toString(r.get("error_msg"), ""));
        m.put("createdAt", String.valueOf(r.get("created_at")));
        return m;
    }
}
