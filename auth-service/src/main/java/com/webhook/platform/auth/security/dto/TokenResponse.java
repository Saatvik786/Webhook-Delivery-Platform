package com.webhook.platform.auth.security.dto;

public record TokenResponse(String accessToken, String refreshToken, String tokenType, long expiresIn) {
}
