package com.webhook.platform.event.projection;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

@Entity
@Table(name = "delivery_status_projections")
@IdClass(DeliveryStatusProjectionId.class)
public class DeliveryStatusProjection {

    public static final String PENDING = "PENDING";
    public static final String RETRYING = "RETRYING";
    public static final String SUCCESS = "SUCCESS";
    public static final String EXHAUSTED = "EXHAUSTED";

    @Id
    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Id
    @Column(name = "event_id", nullable = false)
    private UUID eventId;

    @Id
    @Column(name = "endpoint_id", nullable = false)
    private UUID endpointId;

    @Column(name = "replay_generation", nullable = false)
    private int replayGeneration;

    @Column(nullable = false, length = 32)
    private String status;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "last_http_status")
    private Integer lastHttpStatus;

    @Column(name = "last_error_code", length = 64)
    private String lastErrorCode;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected DeliveryStatusProjection() {
    }

    public DeliveryStatusProjection(
            UUID tenantId,
            UUID eventId,
            UUID endpointId,
            int replayGeneration,
            String status,
            int attemptCount,
            Integer lastHttpStatus,
            String lastErrorCode,
            Instant updatedAt) {
        this.tenantId = tenantId;
        this.eventId = eventId;
        this.endpointId = endpointId;
        this.replayGeneration = replayGeneration;
        this.status = status;
        this.attemptCount = attemptCount;
        this.lastHttpStatus = lastHttpStatus;
        this.lastErrorCode = lastErrorCode;
        this.updatedAt = updatedAt;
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

    public int getAttemptCount() {
        return attemptCount;
    }

    public Integer getLastHttpStatus() {
        return lastHttpStatus;
    }

    public String getLastErrorCode() {
        return lastErrorCode;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void apply(
            int replayGeneration,
            String status,
            int attemptCount,
            Integer lastHttpStatus,
            String lastErrorCode,
            Instant updatedAt) {
        this.replayGeneration = replayGeneration;
        this.status = status;
        this.attemptCount = attemptCount;
        this.lastHttpStatus = lastHttpStatus;
        this.lastErrorCode = lastErrorCode;
        this.updatedAt = updatedAt;
    }
}
