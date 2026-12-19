package com.webhook.platform.auth.apikey.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateApiKeyRequest(
        @NotBlank @Size(max = 200) String name,
        @Size(max = 500) String scopes,
        @Min(1) @Max(10_000) Integer rateLimitPerMinute) {
}
