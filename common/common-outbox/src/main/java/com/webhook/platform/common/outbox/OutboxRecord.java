package com.webhook.platform.common.outbox;

import java.time.Instant;
import java.util.UUID;

import com.webhook.platform.common.amqp.MessageEnvelope;

/**
 * Transport view of an unpublished outbox row. Each service persists its own table (no shared JPA).
 */
public record OutboxRecord(
        Long id,
        UUID messageId,
        UUID tenantId,
        String exchange,
        String routingKey,
        MessageEnvelope envelope,
        Instant occurredAt) {
}
