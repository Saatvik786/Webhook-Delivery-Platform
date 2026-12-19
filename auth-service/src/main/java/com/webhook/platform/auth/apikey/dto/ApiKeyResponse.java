package com.webhook.platform.auth.apikey.dto;

import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiKeyResponse(
        UUID id,
        String name,
        String prefix,
        String scopes,
        int rateLimitPerMinute,
        Instant expiresAt,
        Instant revokedAt,
        Instant createdAt,
        String key) {
}
