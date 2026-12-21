package com.kbplatform.common.security;

import com.kbplatform.common.api.ErrorCode;
import com.kbplatform.common.exception.BizException;

public final class UserContext {
    private static final ThreadLocal<UserPrincipal> HOLDER = new ThreadLocal<>();

    private UserContext() {}

    public static void set(UserPrincipal principal) {
        HOLDER.set(principal);
    }

    public static UserPrincipal get() {
        return HOLDER.get();
    }

    public static UserPrincipal require() {
        UserPrincipal p = HOLDER.get();
        if (p == null || p.userId() == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        return p;
    }

    public static void clear() {
        HOLDER.remove();
    }
}
