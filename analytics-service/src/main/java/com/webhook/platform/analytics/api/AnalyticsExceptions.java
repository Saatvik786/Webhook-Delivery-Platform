package com.webhook.platform.analytics.api;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public final class AnalyticsExceptions {

    private AnalyticsExceptions() {
    }

    public static ResponseStatusException badRequest(String detail) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, detail);
    }
}
