package com.kbplatform.system.aop;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kbplatform.common.security.UserContext;
import com.kbplatform.common.security.UserPrincipal;
import com.kbplatform.common.util.SnowflakeId;
import com.kbplatform.common.util.TraceIdHolder;
import jakarta.servlet.http.HttpServletRequest;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Aspect
@Component
public class OperLogAspect {
    private static final Logger log = LoggerFactory.getLogger(OperLogAspect.class);
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public OperLogAspect(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    @Around("@annotation(operLog)")
    public Object around(ProceedingJoinPoint pjp, OperLog operLog) throws Throwable {
        long start = System.currentTimeMillis();
        String status = "SUCCESS";
        String errMsg = null;
        try {
            return pjp.proceed();
        } catch (Throwable t) {
            status = "ERROR";
            errMsg = truncate(t.getMessage(), 480);
            throw t;
        } finally {
            long cost = System.currentTimeMillis() - start;
            try {
                ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
                HttpServletRequest req = attrs == null ? null : attrs.getRequest();
                UserPrincipal user = UserContext.get();
                String params = sanitizeParams(pjp.getArgs());
                jdbcTemplate.update("""
                        INSERT INTO sys_oper_log
                        (id, trace_id, user_id, username, module, action, http_method, request_uri, request_params, status, error_msg, duration_ms)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                        SnowflakeId.nextId(),
                        TraceIdHolder.getOrEmpty(),
                        user == null ? null : user.userId(),
                        user == null ? "anonymous" : user.username(),
                        operLog.module(),
                        operLog.action(),
                        req == null ? "" : req.getMethod(),
                        req == null ? "" : req.getRequestURI(),
                        params,
                        status,
                        errMsg,
                        (int) cost
                );
            } catch (Exception e) {
                log.warn("Failed to persist oper log: {}", e.getMessage());
            }
        }
    }

    private String sanitizeParams(Object[] args) {
        if (args == null || args.length == 0) return "";
        try {
            String raw = objectMapper.writeValueAsString(args);
            raw = raw.replaceAll("(?i)\"(password|newPassword|apiKey|token)\"\\s*:\\s*\"[^\"]*\"", "\"$1\":\"***\"");
            return truncate(raw, 1000);
        } catch (Exception e) {
            return "[unserializable]";
        }
    }

    private String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }
}
