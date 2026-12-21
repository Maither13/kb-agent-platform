package com.kbplatform.common.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

public class JwtUtil {
    private final SecretKey key;
    private final Duration ttl;

    public JwtUtil(String secret, Duration ttl) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            byte[] padded = new byte[32];
            System.arraycopy(bytes, 0, padded, 0, bytes.length);
            for (int i = bytes.length; i < 32; i++) {
                padded[i] = (byte) ('a' + (i % 26));
            }
            bytes = padded;
        }
        this.key = Keys.hmacShaKeyFor(bytes);
        this.ttl = ttl;
    }

    public String createToken(Long userId, String username, String nickname, List<Long> roleIds, List<String> roleCodes) {
        Instant now = Instant.now();
        Instant exp = now.plus(ttl);
        String jti = UUID.randomUUID().toString().replace("-", "");
        return Jwts.builder()
                .id(jti)
                .subject(String.valueOf(userId))
                .claim("username", username)
                .claim("nickname", nickname)
                .claim("roleIds", roleIds.stream().map(String::valueOf).toList())
                .claim("roleCodes", roleCodes)
                .issuedAt(Date.from(now))
                .expiration(Date.from(exp))
                .signWith(key)
                .compact();
    }

    @SuppressWarnings("unchecked")
    public JwtClaims parse(String token) {
        Claims c = Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
        Long userId = Long.parseLong(c.getSubject());
        List<String> roleIdStrs = c.get("roleIds", List.class);
        List<Long> roleIds = roleIdStrs == null ? List.of() : roleIdStrs.stream().map(Long::parseLong).toList();
        List<String> roleCodes = c.get("roleCodes", List.class);
        return new JwtClaims(
                userId,
                c.get("username", String.class),
                c.get("nickname", String.class),
                roleIds,
                roleCodes == null ? List.of() : roleCodes,
                c.getId(),
                c.getExpiration().getTime()
        );
    }

    public long getTtlSeconds() {
        return ttl.toSeconds();
    }
}
