package com.webhook.platform.webhook.endpoint.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateEndpointRequest(
        @NotBlank @Size(max = 2048) String url,
        @Size(max = 500) String description,
        @Min(1) @Max(30000) Integer timeoutMs,
        @Min(0) @Max(20) Integer maxRetries,
        @NotBlank String status) {
}
