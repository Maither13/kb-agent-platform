package com.kbplatform.common.api;

import com.kbplatform.common.util.TraceIdHolder;

import java.time.Instant;

public record R<T>(
        int code,
        String message,
        String traceId,
        T data,
        long timestamp
) {
    public static <T> R<T> ok(T data) {
        return new R<>(200, "ok", TraceIdHolder.getOrEmpty(), data, Instant.now().toEpochMilli());
    }

    public static <T> R<T> ok() {
        return ok(null);
    }

    public static <T> R<T> ok(String message, T data) {
        return new R<>(200, message, TraceIdHolder.getOrEmpty(), data, Instant.now().toEpochMilli());
    }

    public static <T> R<T> fail(int code, String message) {
        return new R<>(code, message, TraceIdHolder.getOrEmpty(), null, Instant.now().toEpochMilli());
    }

    public static <T> R<T> fail(ErrorCode errorCode) {
        return fail(errorCode.getCode(), errorCode.getMessage());
    }

    public static <T> R<T> fail(ErrorCode errorCode, String detail) {
        return fail(errorCode.getCode(), detail == null || detail.isBlank() ? errorCode.getMessage() : detail);
    }
}
