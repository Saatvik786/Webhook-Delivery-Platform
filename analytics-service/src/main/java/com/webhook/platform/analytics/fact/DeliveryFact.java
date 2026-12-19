package com.webhook.platform.analytics.fact;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "delivery_facts")
public class DeliveryFact {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "event_id", nullable = false)
    private UUID eventId;

    @Column(name = "endpoint_id", nullable = false)
    private UUID endpointId;

    @Column(name = "replay_generation", nullable = false)
    private int replayGeneration;

    @Column(nullable = false, length = 32)
    private String status;

    @Column(name = "http_status")
    private Integer httpStatus;

    @Column(name = "latency_ms")
    private Integer latencyMs;

    @Column(name = "error_code", length = 64)
    private String errorCode;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(name = "message_id", nullable = false)
    private UUID messageId;

    protected DeliveryFact() {
    }

    public DeliveryFact(
            UUID id,
            UUID tenantId,
            UUID eventId,
            UUID endpointId,
            int replayGeneration,
            String status,
            Integer httpStatus,
            Integer latencyMs,
            String errorCode,
            Instant occurredAt,
            UUID messageId) {
        this.id = id;
        this.tenantId = tenantId;
        this.eventId = eventId;
        this.endpointId = endpointId;
        this.replayGeneration = replayGeneration;
        this.status = status;
        this.httpStatus = httpStatus;
        this.latencyMs = latencyMs;
        this.errorCode = errorCode;
        this.occurredAt = occurredAt;
        this.messageId = messageId;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getEventId() {
        return eventId;
    }

    public UUID getEndpointId() {
        return endpointId;
    }

    public int getReplayGeneration() {
        return replayGeneration;
    }

    public String getStatus() {
        return status;
    }

    public Integer getHttpStatus() {
        return httpStatus;
    }

    public Integer getLatencyMs() {
        return latencyMs;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public UUID getMessageId() {
        return messageId;
    }
}
