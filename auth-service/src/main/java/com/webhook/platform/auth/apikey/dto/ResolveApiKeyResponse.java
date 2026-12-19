package com.webhook.platform.auth.apikey.dto;

public record ResolveApiKeyResponse(String accessToken, long expiresIn, int rateLimitPerMinute) {
}
