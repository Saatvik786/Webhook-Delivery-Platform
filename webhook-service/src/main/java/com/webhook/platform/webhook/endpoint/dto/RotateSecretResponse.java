package com.webhook.platform.webhook.endpoint.dto;

import java.util.UUID;

public record RotateSecretResponse(UUID id, String signingSecret, long secretVersion) {
}
