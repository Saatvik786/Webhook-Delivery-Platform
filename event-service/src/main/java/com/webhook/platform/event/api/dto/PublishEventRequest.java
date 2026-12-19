package com.webhook.platform.event.api.dto;

import java.util.Map;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PublishEventRequest(
        @NotBlank @Size(max = 200) String eventType,
        @NotNull Map<String, Object> payload,
        @Size(max = 200) String source) {
}
