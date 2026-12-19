package com.webhook.platform.common.security;

import java.util.UUID;

public record TenantContext(UUID tenantId, UUID principalId, String role, String tokenType) {
}
