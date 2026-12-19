package com.webhook.platform.webhook.endpoint;

import java.net.URI;

import com.webhook.platform.webhook.exception.WebhookExceptions;

public final class EndpointUrlValidator {

    private EndpointUrlValidator() {
    }

    public static String requireHttpsUrl(String raw) {
        if (raw == null || raw.isBlank()) {
            throw WebhookExceptions.badRequest("url is required");
        }
        URI uri;
        try {
            uri = URI.create(raw.trim());
        } catch (IllegalArgumentException ex) {
            throw WebhookExceptions.badRequest("url is not a valid URI");
        }
        if (!"https".equalsIgnoreCase(uri.getScheme())) {
            throw WebhookExceptions.badRequest("url must use https");
        }
        if (uri.getHost() == null || uri.getHost().isBlank()) {
            throw WebhookExceptions.badRequest("url host is required");
        }
        if (uri.getUserInfo() != null) {
            throw WebhookExceptions.badRequest("url must not contain userinfo");
        }
        return uri.toString();
    }
}
