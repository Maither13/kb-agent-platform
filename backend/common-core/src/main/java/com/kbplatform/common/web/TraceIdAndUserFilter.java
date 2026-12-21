package com.kbplatform.common.web;

import com.kbplatform.common.constant.SecurityConstants;
import com.kbplatform.common.security.UserContext;
import com.kbplatform.common.security.UserPrincipal;
import com.kbplatform.common.util.TraceIdHolder;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

@Order(Ordered.HIGHEST_PRECEDENCE)
public class TraceIdAndUserFilter extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String traceId = request.getHeader(SecurityConstants.HEADER_TRACE_ID);
        if (traceId == null || traceId.isBlank()) {
            traceId = TraceIdHolder.newTraceId();
        }
        TraceIdHolder.set(traceId);
        response.setHeader(SecurityConstants.HEADER_TRACE_ID, traceId);

        try {
            String userIdStr = request.getHeader(SecurityConstants.HEADER_USER_ID);
            if (userIdStr != null && !userIdStr.isBlank()) {
                Long userId = Long.parseLong(userIdStr.trim());
                String username = decode(request.getHeader(SecurityConstants.HEADER_USERNAME));
                String nickname = decode(request.getHeader(SecurityConstants.HEADER_NICKNAME));
                List<Long> roleIds = parseLongList(request.getHeader(SecurityConstants.HEADER_ROLE_IDS));
                List<String> roleCodes = parseStrList(request.getHeader(SecurityConstants.HEADER_ROLE_CODES));
                UserContext.set(new UserPrincipal(userId, username, nickname, roleIds, roleCodes));
            }
            filterChain.doFilter(request, response);
        } finally {
            UserContext.clear();
            TraceIdHolder.clear();
        }
    }

    private String decode(String v) {
        if (v == null || v.isBlank()) return "";
        try {
            return URLDecoder.decode(v, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return v;
        }
    }

    private List<Long> parseLongList(String v) {
        if (v == null || v.isBlank()) return List.of();
        return Arrays.stream(v.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(Long::parseLong)
                .toList();
    }

    private List<String> parseStrList(String v) {
        if (v == null || v.isBlank()) return List.of();
        return Arrays.stream(v.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }
}
