package com.kbplatform.common.constant;

public final class SecurityConstants {
    private SecurityConstants() {}

    public static final String HEADER_AUTHORIZATION = "Authorization";
    public static final String BEARER_PREFIX = "Bearer ";
    public static final String HEADER_TRACE_ID = "X-Trace-Id";
    public static final String HEADER_USER_ID = "X-User-Id";
    public static final String HEADER_USERNAME = "X-Username";
    public static final String HEADER_NICKNAME = "X-Nickname";
    public static final String HEADER_ROLE_IDS = "X-Role-Ids";
    public static final String HEADER_ROLE_CODES = "X-Role-Codes";
    public static final String HEADER_INTERNAL_TOKEN = "X-Internal-Token";
    public static final String MDC_TRACE_ID = "traceId";
    public static final String ROLE_ADMIN = "ADMIN";
    public static final String ROLE_SUPERVISOR = "SUPPORT_LEAD";
    public static final String ROLE_EMPLOYEE = "EMPLOYEE";
    public static final String PERM_TYPE_KB = "KB";
    public static final String PERM_TYPE_TOOL = "TOOL";
}
