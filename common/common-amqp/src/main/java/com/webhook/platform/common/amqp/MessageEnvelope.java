package com.webhook.platform.common.amqp;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record MessageEnvelope(
        UUID messageId, UUID tenantId, String type, Instant occurredAt, Map<String, Object> payload) {
}
