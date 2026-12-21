package com.kbplatform.common.util;

import com.kbplatform.common.constant.SecurityConstants;
import org.slf4j.MDC;

import java.util.UUID;

public final class TraceIdHolder {
    private TraceIdHolder() {}

    public static String newTraceId() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }

    public static void set(String traceId) {
        if (traceId == null || traceId.isBlank()) {
            MDC.remove(SecurityConstants.MDC_TRACE_ID);
        } else {
            MDC.put(SecurityConstants.MDC_TRACE_ID, traceId);
        }
    }

    public static String get() {
        return MDC.get(SecurityConstants.MDC_TRACE_ID);
    }

    public static String getOrEmpty() {
        String id = MDC.get(SecurityConstants.MDC_TRACE_ID);
        return id == null ? "" : id;
    }

    public static String getOrCreate() {
        String id = get();
        if (id == null || id.isBlank()) {
            id = newTraceId();
            set(id);
        }
        return id;
    }

    public static void clear() {
        MDC.remove(SecurityConstants.MDC_TRACE_ID);
    }
}
