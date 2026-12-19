package com.webhook.platform.gateway.auth;

public class AuthUnavailableException extends RuntimeException {

    public AuthUnavailableException() {
        super("Auth service is unavailable");
    }

    public AuthUnavailableException(Throwable cause) {
        super("Auth service is unavailable", cause);
    }
}
