package com.webhook.platform.auth.user.dto;

import java.util.UUID;

public record MeResponse(UUID userId, UUID tenantId, String tenantSlug, String email, String role) {
}
