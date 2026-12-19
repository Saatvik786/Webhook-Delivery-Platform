package com.webhook.platform.delivery.http;

public record HttpPostResult(boolean success, Integer httpStatus, String errorCode, String sanitizedMessage, int latencyMs) {

    public static HttpPostResult ok(int status, int latencyMs) {
        return new HttpPostResult(true, status, null, null, latencyMs);
    }

    public static HttpPostResult fail(Integer status, String errorCode, String message, int latencyMs) {
        return new HttpPostResult(false, status, errorCode, ErrorSanitizer.sanitize(message), latencyMs);
    }
}
