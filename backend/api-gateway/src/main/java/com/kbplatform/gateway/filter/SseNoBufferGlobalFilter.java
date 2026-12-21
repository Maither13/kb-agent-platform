package com.kbplatform.gateway.filter;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Ensures SSE stream endpoints bypass response buffering and proxy caching.
 */
@Component
public class SseNoBufferGlobalFilter implements GlobalFilter, Ordered {
    @Override
    public int getOrder() {
        return -50;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        if (path.startsWith("/api/ai/chat/stream")) {
            ServerHttpResponse response = exchange.getResponse();
            response.beforeCommit(() -> {
                HttpHeaders headers = response.getHeaders();
                headers.set(HttpHeaders.CACHE_CONTROL, "no-cache, no-transform");
                headers.set("X-Accel-Buffering", "no");
                headers.set(HttpHeaders.CONNECTION, "keep-alive");
                headers.remove(HttpHeaders.CONTENT_LENGTH);
                return Mono.empty();
            });
        }
        return chain.filter(exchange);
    }
}
