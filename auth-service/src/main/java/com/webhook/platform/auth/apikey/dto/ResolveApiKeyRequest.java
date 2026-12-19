package com.webhook.platform.auth.apikey.dto;

import jakarta.validation.constraints.NotBlank;

public record ResolveApiKeyRequest(@NotBlank String keyHash) {
}
