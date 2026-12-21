package com.kbplatform.common.security;

import com.kbplatform.common.constant.SecurityConstants;

import java.util.List;

public record UserPrincipal(
        Long userId,
        String username,
        String nickname,
        List<Long> roleIds,
        List<String> roleCodes
) {
    public boolean isAdmin() {
        return roleCodes != null && roleCodes.contains(SecurityConstants.ROLE_ADMIN);
    }

    public boolean isSupervisorOrAdmin() {
        return roleCodes != null && (roleCodes.contains(SecurityConstants.ROLE_ADMIN)
                || roleCodes.contains(SecurityConstants.ROLE_SUPERVISOR));
    }

    public String roleIdsHeader() {
        if (roleIds == null || roleIds.isEmpty()) {
            return "";
        }
        return String.join(",", roleIds.stream().map(String::valueOf).toList());
    }

    public String roleCodesHeader() {
        if (roleCodes == null || roleCodes.isEmpty()) {
            return "";
        }
        return String.join(",", roleCodes);
    }
}
