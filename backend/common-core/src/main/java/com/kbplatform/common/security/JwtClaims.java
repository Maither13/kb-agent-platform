package com.kbplatform.common.security;

import java.util.List;

public record JwtClaims(
        Long userId,
        String username,
        String nickname,
        List<Long> roleIds,
        List<String> roleCodes,
        String jti,
        long expiresAtEpochMs
) {
}
