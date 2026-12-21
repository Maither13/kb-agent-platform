package com.kbplatform.stats.controller;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kbplatform.common.api.R;
import com.kbplatform.common.security.UserContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@RestController
@RequestMapping("/api/stats")
public class StatsController {
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public StatsController(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    @GetMapping("/overview")
    public R<Map<String, Object>> overview(@RequestParam(defaultValue = "30") int days) {
        UserContext.require();
        LocalDate sinceDate = LocalDate.now().minusDays(Math.max(1, days) - 1L);
        List<Map<String, Object>> calls = jdbcTemplate.queryForList("""
                SELECT user_id, provider, model_name, prompt_tokens, completion_tokens, ttft_ms, total_ms,
                       hit_chunk_count, is_refused, status, created_at
                FROM ai_call_log
                ORDER BY created_at ASC
                """);

        long totalCalls = 0, todayCalls = 0, weekCalls = 0, promptTokens = 0, compTokens = 0;
        long ttftSum = 0, totalMsSum = 0, localCalls = 0, remoteCalls = 0, hitCalls = 0;
        Set<Object> activeUsers = new HashSet<>();
        Map<String, Long> dailyCalls = new TreeMap<>();
        Map<String, Long> dailyTokens = new TreeMap<>();
        Map<String, Long> providerDist = new LinkedHashMap<>();

        LocalDate today = LocalDate.now();
        LocalDate weekStart = today.minusDays(6);
        for (int i = 0; i < Math.min(days, 30); i++) {
            String d = sinceDate.plusDays(i).toString();
            dailyCalls.put(d, 0L);
            dailyTokens.put(d, 0L);
        }

        for (Map<String, Object> r : calls) {
            LocalDate d = extractDate(r.get("created_at"));
            if (d.isBefore(sinceDate)) continue;
            totalCalls++;
            if (d.equals(today)) todayCalls++;
            if (!d.isBefore(weekStart)) weekCalls++;
            activeUsers.add(r.get("user_id"));

            long pt = num(r.get("prompt_tokens"));
            long ct = num(r.get("completion_tokens"));
            promptTokens += pt;
            compTokens += ct;
            ttftSum += num(r.get("ttft_ms"));
            totalMsSum += num(r.get("total_ms"));
            if (num(r.get("hit_chunk_count")) > 0) hitCalls++;

            String provider = Objects.toString(r.get("provider"), "mock").toLowerCase(Locale.ROOT);
            providerDist.merge(provider, 1L, Long::sum);
            if (provider.contains("mock") || provider.contains("ollama")) {
                localCalls++;
            } else {
                remoteCalls++;
            }

            String dk = d.toString();
            if (dailyCalls.containsKey(dk)) {
                dailyCalls.merge(dk, 1L, Long::sum);
                dailyTokens.merge(dk, pt + ct, Long::sum);
            }
        }

        // Ticket analytics
        List<Map<String, Object>> tickets = jdbcTemplate.queryForList(
                "SELECT status, source_type, created_at, resolved_at FROM biz_ticket");
        long ticketTotal = tickets.size();
        long agentTickets = 0;
        Map<String, Long> ticketStatusDist = new LinkedHashMap<>();
        ticketStatusDist.put("OPEN", 0L);
        ticketStatusDist.put("IN_PROGRESS", 0L);
        ticketStatusDist.put("RESOLVED", 0L);
        ticketStatusDist.put("CLOSED", 0L);
        double resolveHoursSum = 0;
        long resolvedCount = 0;

        for (Map<String, Object> t : tickets) {
            String st = Objects.toString(t.get("status"), "OPEN");
            ticketStatusDist.merge(st, 1L, Long::sum);
            if ("AGENT".equalsIgnoreCase(Objects.toString(t.get("source_type"), ""))) {
                agentTickets++;
            }
            if (t.get("resolved_at") != null && t.get("created_at") != null) {
                LocalDateTime c = extractDateTime(t.get("created_at"));
                LocalDateTime res = extractDateTime(t.get("resolved_at"));
                if (c != null && res != null && !res.isBefore(c)) {
                    resolveHoursSum += Duration.between(c, res).toMinutes() / 60.0;
                    resolvedCount++;
                }
            }
        }

        long totalTokens = promptTokens + compTokens;
        double estCostYuan = Math.round(((promptTokens / 1000.0) * 0.004 + (compTokens / 1000.0) * 0.012) * 100.0) / 100.0;
        double ragHitRate = totalCalls == 0 ? 0.0 : round1((hitCalls * 100.0) / totalCalls);
        double agentTicketRate = ticketTotal == 0 ? 0.0 : round1((agentTickets * 100.0) / ticketTotal);

        List<Map<String, Object>> trends = new ArrayList<>();
        for (String dk : dailyCalls.keySet()) {
            trends.add(Map.of("date", dk, "calls", dailyCalls.get(dk), "tokens", dailyTokens.get(dk)));
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("totalCalls", totalCalls);
        out.put("todayCalls", todayCalls);
        out.put("weekCalls", weekCalls);
        out.put("activeUsers", activeUsers.size());
        out.put("promptTokens", promptTokens);
        out.put("completionTokens", compTokens);
        out.put("totalTokens", totalTokens);
        out.put("estimatedCostYuan", estCostYuan);
        out.put("avgTtftMs", totalCalls == 0 ? 0 : Math.round((double) ttftSum / totalCalls));
        out.put("avgTotalMs", totalCalls == 0 ? 0 : Math.round((double) totalMsSum / totalCalls));
        out.put("localCalls", localCalls);
        out.put("remoteCalls", remoteCalls);
        out.put("ragHitRate", ragHitRate);
        out.put("providerDistribution", providerDist.entrySet().stream()
                .map(e -> Map.of("name", e.getKey(), "value", e.getValue())).toList());
        out.put("dailyTrend", trends);
        out.put("ticketTotal", ticketTotal);
        out.put("agentTicketCount", agentTickets);
        out.put("agentTicketRate", agentTicketRate);
        out.put("avgResolveHours", resolvedCount == 0 ? 0.0 : round1(resolveHoursSum / resolvedCount));
        out.put("ticketStatusDistribution", ticketStatusDist.entrySet().stream()
                .map(e -> Map.of("name", e.getKey(), "value", e.getValue())).toList());
        return R.ok(out);
    }

    @GetMapping("/rag")
    public R<Map<String, Object>> ragStats() {
        UserContext.require();
        List<Map<String, Object>> calls = jdbcTemplate.queryForList(
                "SELECT question_summary, hit_chunk_count, is_refused FROM ai_call_log");
        long total = calls.size(), hit = 0, refused = 0;
        Map<String, Long> unanswered = new HashMap<>();
        Map<String, Long> hotQuestions = new HashMap<>();
        for (Map<String, Object> r : calls) {
            String q = Objects.toString(r.get("question_summary"), "").trim();
            if (!q.isEmpty()) hotQuestions.merge(q, 1L, Long::sum);
            boolean isHit = num(r.get("hit_chunk_count")) > 0;
            boolean isRef = num(r.get("is_refused")) == 1;
            if (isHit) hit++;
            if (isRef) {
                refused++;
                if (!q.isEmpty()) unanswered.merge(q, 1L, Long::sum);
            }
        }

        List<Map<String, Object>> feedbacks = jdbcTemplate.queryForList("SELECT rating FROM ai_feedback");
        long likes = feedbacks.stream().filter(f -> num(f.get("rating")) > 0).count();
        long dislikes = feedbacks.stream().filter(f -> num(f.get("rating")) < 0).count();

        List<Map<String, Object>> unansweredTop = unanswered.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .limit(10)
                .map(e -> Map.<String, Object>of("question", e.getKey(), "count", e.getValue()))
                .toList();

        List<Map<String, Object>> hotTop = hotQuestions.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .limit(10)
                .map(e -> Map.<String, Object>of("question", e.getKey(), "count", e.getValue()))
                .toList();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("totalQueries", total);
        out.put("hitCount", hit);
        out.put("refusedCount", refused);
        out.put("hitRate", total == 0 ? 0.0 : round1((hit * 100.0) / total));
        out.put("refusalRate", total == 0 ? 0.0 : round1((refused * 100.0) / total));
        out.put("likes", likes);
        out.put("dislikes", dislikes);
        out.put("satisfactionRate", (likes + dislikes) == 0 ? 0.0 : round1((likes * 100.0) / (likes + dislikes)));
        out.put("unansweredTop10", unansweredTop);
        out.put("hotQuestionsTop10", hotTop);
        return R.ok(out);
    }

    @GetMapping("/tools")
    public R<Map<String, Object>> toolStats() {
        UserContext.require();
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT tool_calls_json FROM ai_call_log WHERE tool_calls_json IS NOT NULL");

        class Acc {
            long total, success, failed, timeout, denied, durationSum;
        }
        Map<String, Acc> stats = new LinkedHashMap<>();
        long grandTotal = 0, grandSuccess = 0;
        for (Map<String, Object> r : rows) {
            String json = Objects.toString(r.get("tool_calls_json"), "[]");
            try {
                List<Map<String, Object>> list = objectMapper.readValue(json, new TypeReference<>() {});
                for (Map<String, Object> item : list) {
                    String name = Objects.toString(item.get("toolName"), "unknown");
                    String status = Objects.toString(item.get("status"), "UNKNOWN").toUpperCase(Locale.ROOT);
                    long dur = num(item.get("durationMs"));
                    Acc a = stats.computeIfAbsent(name, k -> new Acc());
                    a.total++;
                    a.durationSum += dur;
                    grandTotal++;
                    switch (status) {
                        case "SUCCESS" -> { a.success++; grandSuccess++; }
                        case "TIMEOUT" -> a.timeout++;
                        case "DENIED" -> a.denied++;
                        default -> a.failed++;
                    }
                }
            } catch (Exception ignored) {}
        }

        List<Map<String, Object>> toolList = stats.entrySet().stream()
                .map(e -> {
                    Acc a = e.getValue();
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("toolName", e.getKey());
                    m.put("total", a.total);
                    m.put("success", a.success);
                    m.put("failed", a.failed);
                    m.put("timeout", a.timeout);
                    m.put("denied", a.denied);
                    m.put("successRate", a.total == 0 ? 0.0 : round1((a.success * 100.0) / a.total));
                    m.put("avgDurationMs", a.total == 0 ? 0 : Math.round((double) a.durationSum / a.total));
                    return m;
                })
                .sorted((x, y) -> Long.compare(((Number) y.get("total")).longValue(), ((Number) x.get("total")).longValue()))
                .toList();

        return R.ok(Map.of(
                "totalToolCalls", grandTotal,
                "overallSuccessRate", grandTotal == 0 ? 0.0 : round1((grandSuccess * 100.0) / grandTotal),
                "tools", toolList
        ));
    }

    private long num(Object o) {
        return o instanceof Number n ? n.longValue() : 0L;
    }

    private double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }

    private LocalDate extractDate(Object o) {
        LocalDateTime dt = extractDateTime(o);
        return dt == null ? LocalDate.now() : dt.toLocalDate();
    }

    private LocalDateTime extractDateTime(Object o) {
        if (o instanceof Timestamp ts) return ts.toLocalDateTime();
        if (o instanceof LocalDateTime ldt) return ldt;
        if (o instanceof java.sql.Date d) return d.toLocalDate().atStartOfDay();
        return null;
    }
}
