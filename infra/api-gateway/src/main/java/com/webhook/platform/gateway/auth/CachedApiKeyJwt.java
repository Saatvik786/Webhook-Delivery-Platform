package com.webhook.platform.gateway.auth;

public record CachedApiKeyJwt(String accessToken, int rateLimitPerMinute) {
}
