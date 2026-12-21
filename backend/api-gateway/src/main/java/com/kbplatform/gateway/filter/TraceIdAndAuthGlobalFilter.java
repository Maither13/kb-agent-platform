package com.kbplatform.gateway.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kbplatform.common.api.ErrorCode;
import com.kbplatform.common.api.R;
import com.kbplatform.common.constant.SecurityConstants;
import com.kbplatform.common.security.JwtClaims;
import com.kbplatform.common.security.JwtUtil;
import com.kbplatform.common.util.TraceIdHolder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class TraceIdAndAuthGlobalFilter implements GlobalFilter, Ordered {
    private static final Logger log = LoggerFactory.getLogger(TraceIdAndAuthGlobalFilter.class);

    private static final List<String> WHITE_LIST = List.of(
            "/api/system/auth/login",
            "/api/system/auth/register",
            "/actuator/health"
    );

    private final JwtUtil jwtUtil;
    private final ObjectMapper objectMapper;
    private final int rateLimitPerMinute;

    private final Map<String, RateBucket> rateBuckets = new ConcurrentHashMap<>();

    public TraceIdAndAuthGlobalFilter(
            JwtUtil jwtUtil,
            ObjectMapper objectMapper,
            @Value("${app.rate-limit.per-minute:240}") int rateLimitPerMinute) {
        this.jwtUtil = jwtUtil;
        this.objectMapper = objectMapper;
        this.rateLimitPerMinute = rateLimitPerMinute;
    }

    @Override
    public int getOrder() {
        return -100;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getURI().getPath();

        String incomingTrace = request.getHeaders().getFirst(SecurityConstants.HEADER_TRACE_ID);
        String traceId = (incomingTrace == null || incomingTrace.isBlank())
                ? TraceIdHolder.newTraceId() : incomingTrace.trim();

        ServerHttpResponse response = exchange.getResponse();
        response.getHeaders().set(SecurityConstants.HEADER_TRACE_ID, traceId);

        if (HttpMethod.OPTIONS.equals(request.getMethod())) {
            return chain.filter(exchange);
        }

        // Prevent external callers from hitting internal microservice endpoints directly
        if (path.startsWith("/internal/") || path.contains("/internal/")) {
            return writeError(response, HttpStatus.FORBIDDEN, ErrorCode.FORBIDDEN, traceId, "禁止外部访问内部接口");
        }

        // Simple fixed-window per-IP rate limiting
        String clientKey = resolveClientIp(request);
        if (!allowRequest(clientKey)) {
            return writeError(response, HttpStatus.TOO_MANY_REQUESTS, ErrorCode.TOO_MANY_REQUESTS, traceId, null);
        }

        // Strip any client-spoofed trusted headers first
        ServerHttpRequest.Builder reqBuilder = request.mutate()
                .headers(h -> {
                    h.remove(SecurityConstants.HEADER_USER_ID);
                    h.remove(SecurityConstants.HEADER_USERNAME);
                    h.remove(SecurityConstants.HEADER_NICKNAME);
                    h.remove(SecurityConstants.HEADER_ROLE_IDS);
                    h.remove(SecurityConstants.HEADER_ROLE_CODES);
                    h.remove(SecurityConstants.HEADER_INTERNAL_TOKEN);
                    h.set(SecurityConstants.HEADER_TRACE_ID, traceId);
                });

        if (isWhitelisted(path)) {
            return chain.filter(exchange.mutate().request(reqBuilder.build()).build());
        }

        String authHeader = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith(SecurityConstants.BEARER_PREFIX)) {
            return writeError(response, HttpStatus.UNAUTHORIZED, ErrorCode.UNAUTHORIZED, traceId, "缺少 Bearer 令牌");
        }
        String token = authHeader.substring(SecurityConstants.BEARER_PREFIX.length()).trim();
        JwtClaims claims;
        try {
            claims = jwtUtil.parse(token);
        } catch (Exception ex) {
            log.warn("JWT validation failed traceId={} path={} err={}", traceId, path, ex.getMessage());
            return writeError(response, HttpStatus.UNAUTHORIZED, ErrorCode.UNAUTHORIZED, traceId, "令牌无效或已过期");
        }

        String roleIds = String.join(",", claims.roleIds().stream().map(String::valueOf).toList());
        String roleCodes = String.join(",", claims.roleCodes());

        reqBuilder.header(SecurityConstants.HEADER_USER_ID, String.valueOf(claims.userId()))
                .header(SecurityConstants.HEADER_USERNAME, encode(claims.username()))
                .header(SecurityConstants.HEADER_NICKNAME, encode(claims.nickname()))
                .header(SecurityConstants.HEADER_ROLE_IDS, roleIds)
                .header(SecurityConstants.HEADER_ROLE_CODES, roleCodes);

        return chain.filter(exchange.mutate().request(reqBuilder.build()).build());
    }

    private boolean isWhitelisted(String path) {
        return WHITE_LIST.stream().anyMatch(path::equals) || path.startsWith("/actuator/");
    }

    private boolean allowRequest(String key) {
        long window = System.currentTimeMillis() / 60_000L;
        RateBucket bucket = rateBuckets.compute(key, (k, existing) -> {
            if (existing == null || existing.window != window) {
                return new RateBucket(window, new AtomicInteger(0));
            }
            return existing;
        });
        if (rateBuckets.size() > 10_000) {
            rateBuckets.entrySet().removeIf(e -> e.getValue().window < window);
        }
        return bucket.count.incrementAndGet() <= rateLimitPerMinute;
    }

    private String resolveClientIp(ServerHttpRequest req) {
        String fwd = req.getHeaders().getFirst("X-Forwarded-For");
        if (fwd != null && !fwd.isBlank()) {
            return fwd.split(",")[0].trim();
        }
        if (req.getRemoteAddress() != null && req.getRemoteAddress().getAddress() != null) {
            return req.getRemoteAddress().getAddress().getHostAddress();
        }
        return "local";
    }

    private String encode(String s) {
        if (s == null) return "";
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private Mono<Void> writeError(ServerHttpResponse response, HttpStatus status, ErrorCode code, String traceId, String msg) {
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        response.getHeaders().set(SecurityConstants.HEADER_TRACE_ID, traceId);
        R<Void> body = new R<>(code.getCode(), msg == null ? code.getMessage() : msg, traceId, null, System.currentTimeMillis());
        try {
            byte[] bytes = objectMapper.writeValueAsBytes(body);
            DataBuffer buf = response.bufferFactory().wrap(bytes);
            return response.writeWith(Mono.just(buf));
        } catch (Exception e) {
            return response.setComplete();
        }
    }

    private record RateBucket(long window, AtomicInteger count) {}
}
