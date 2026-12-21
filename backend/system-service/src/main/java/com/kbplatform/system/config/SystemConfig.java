package com.kbplatform.system.config;

import com.kbplatform.common.security.JwtUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;

@Configuration
public class SystemConfig {
    @Bean
    public JwtUtil jwtUtil(
            @Value("${app.jwt.secret:kb-agent-platform-dev-secret-key-please-change-in-prod-2026}") String secret,
            @Value("${app.jwt.expire-minutes:720}") long expireMinutes) {
        return new JwtUtil(secret, Duration.ofMinutes(expireMinutes));
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
