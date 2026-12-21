package com.kbplatform.common.api;

public enum ErrorCode {
    OK(200, "ok"),
    BAD_REQUEST(400, "请求参数不正确"),
    UNAUTHORIZED(401, "未登录或令牌已失效"),
    FORBIDDEN(403, "无权访问该资源"),
    NOT_FOUND(404, "资源不存在"),
    CONFLICT(409, "数据已存在或状态冲突"),
    TOO_MANY_REQUESTS(429, "请求过于频繁，请稍后重试"),
    AI_TIMEOUT(504, "AI 模型或工具调用超时"),
    AI_LOOP_DETECTED(422, "检测到重复工具调用，已安全终止"),
    AI_STEP_LIMIT(422, "超过单轮最大工具调用步数"),
    INTERNAL_ERROR(500, "服务器内部错误");

    private final int code;
    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }

    public int getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }
}
