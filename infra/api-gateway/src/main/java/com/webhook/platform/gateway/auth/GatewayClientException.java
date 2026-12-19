package com.webhook.platform.gateway.auth;

import org.springframework.http.HttpStatus;

public class GatewayClientException extends RuntimeException {

    private final HttpStatus status;
    private final String title;

    public GatewayClientException(HttpStatus status, String title, String detail) {
        super(detail);
        this.status = status;
        this.title = title;
    }

    public HttpStatus status() {
        return status;
    }

    public String title() {
        return title;
    }

    public String detail() {
        return getMessage();
    }

    public static GatewayClientException unauthorized(String detail) {
        return new GatewayClientException(HttpStatus.UNAUTHORIZED, "Unauthorized", detail);
    }

    public static GatewayClientException badRequest(String detail) {
        return new GatewayClientException(HttpStatus.BAD_REQUEST, "Bad Request", detail);
    }
}
