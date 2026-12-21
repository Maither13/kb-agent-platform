package com.kbplatform.common.web;

import com.kbplatform.common.constant.SecurityConstants;
import com.kbplatform.common.security.UserContext;
import com.kbplatform.common.security.UserPrincipal;
import com.kbplatform.common.util.TraceIdHolder;
import feign.RequestInterceptor;
import feign.RequestTemplate;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

public class FeignHeaderInterceptor implements RequestInterceptor {
    private final String internalToken;

    public FeignHeaderInterceptor(String internalToken) {
        this.internalToken = internalToken;
    }

    @Override
    public void apply(RequestTemplate template) {
        String traceId = TraceIdHolder.get();
        if (traceId != null && !traceId.isBlank()) {
            template.header(SecurityConstants.HEADER_TRACE_ID, traceId);
        }
        if (internalToken != null && !internalToken.isBlank()) {
            template.header(SecurityConstants.HEADER_INTERNAL_TOKEN, internalToken);
        }
        UserPrincipal p = UserContext.get();
        if (p != null) {
            template.header(SecurityConstants.HEADER_USER_ID, String.valueOf(p.userId()));
            template.header(SecurityConstants.HEADER_USERNAME, encode(p.username()));
            template.header(SecurityConstants.HEADER_NICKNAME, encode(p.nickname()));
            template.header(SecurityConstants.HEADER_ROLE_IDS, p.roleIdsHeader());
            template.header(SecurityConstants.HEADER_ROLE_CODES, p.roleCodesHeader());
        }
    }

    private String encode(String s) {
        if (s == null) return "";
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }
}
