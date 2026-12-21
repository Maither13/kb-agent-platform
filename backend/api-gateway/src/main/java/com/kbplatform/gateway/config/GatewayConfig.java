package com.kbplatform.gateway.config;

import com.kbplatform.common.security.JwtUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
public class GatewayConfig {
    @Bean
    public JwtUtil jwtUtil(
            @Value("${app.jwt.secret:kb-agent-platform-dev-secret-key-please-change-in-prod-2026}") String secret,
            @Value("${app.jwt.expire-minutes:720}") long expireMinutes) {
        return new JwtUtil(secret, Duration.ofMinutes(expireMinutes));
    }
}
