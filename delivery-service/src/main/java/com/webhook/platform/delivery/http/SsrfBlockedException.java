package com.webhook.platform.delivery.http;

public class SsrfBlockedException extends RuntimeException {

    public SsrfBlockedException(String reason) {
        super(reason);
    }
}
