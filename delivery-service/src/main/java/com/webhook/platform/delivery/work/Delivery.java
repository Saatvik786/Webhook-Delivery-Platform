package com.webhook.platform.delivery.work;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "deliveries")
public class Delivery {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "event_id", nullable = false)
    private UUID eventId;

    @Column(name = "endpoint_id", nullable = false)
    private UUID endpointId;

    @Column(name = "event_type", nullable = false, length = 200)
    private String eventType;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> payload;

    @Column(name = "replay_generation", nullable = false)
    private int replayGeneration;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private DeliveryStatus status;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "max_attempts", nullable = false)
    private int maxAttempts;

    @Column(name = "prepare_retry_count", nullable = false)
    private int prepareRetryCount;

    @Column(name = "next_attempt_at")
    private Instant nextAttemptAt;

    @Column(name = "last_error_code", length = 64)
    private String lastErrorCode;

    @Column(name = "last_http_status")
    private Integer lastHttpStatus;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Delivery() {
    }

    public Delivery(
            UUID id,
            UUID tenantId,
            UUID eventId,
            UUID endpointId,
            String eventType,
            Map<String, Object> payload,
            int maxAttempts,
            Instant now) {
        this.id = id;
        this.tenantId = tenantId;
        this.eventId = eventId;
        this.endpointId = endpointId;
        this.eventType = eventType;
        this.payload = payload;
        this.replayGeneration = 0;
        this.status = DeliveryStatus.PENDING;
        this.attemptCount = 0;
        this.maxAttempts = Math.max(1, maxAttempts);
        this.prepareRetryCount = 0;
        this.createdAt = now;
        this.updatedAt = now;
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

    public String getEventType() {
        return eventType;
    }

    public Map<String, Object> getPayload() {
        return payload;
    }

    public int getReplayGeneration() {
        return replayGeneration;
    }

    public DeliveryStatus getStatus() {
        return status;
    }

    public int getAttemptCount() {
        return attemptCount;
    }

    public int getMaxAttempts() {
        return maxAttempts;
    }

    public int getPrepareRetryCount() {
        return prepareRetryCount;
    }

    public Instant getNextAttemptAt() {
        return nextAttemptAt;
    }

    public String getLastErrorCode() {
        return lastErrorCode;
    }

    public Integer getLastHttpStatus() {
        return lastHttpStatus;
    }

    public boolean isInFlight() {
        return status == DeliveryStatus.PENDING || status == DeliveryStatus.RETRYING;
    }

    public boolean isTerminal() {
        return status == DeliveryStatus.SUCCESS || status == DeliveryStatus.EXHAUSTED;
    }

    public void snapshotMaxAttempts(int maxAttempts) {
        this.maxAttempts = Math.max(1, maxAttempts);
    }

    public void markPrepareRetry(Instant nextAttemptAt, Instant now) {
        this.prepareRetryCount++;
        this.status = DeliveryStatus.PENDING;
        this.nextAttemptAt = nextAttemptAt;
        this.lastErrorCode = com.webhook.platform.delivery.http.ErrorCodes.PROJECTION_NOT_READY;
        this.updatedAt = now;
    }

    public void markSuccess(Integer httpStatus, Instant now) {
        this.status = DeliveryStatus.SUCCESS;
        this.attemptCount++;
        this.lastHttpStatus = httpStatus;
        this.lastErrorCode = null;
        this.nextAttemptAt = null;
        this.updatedAt = now;
    }

    public void markRetrying(Integer httpStatus, String errorCode, Instant nextAttemptAt, Instant now) {
        this.status = DeliveryStatus.RETRYING;
        this.attemptCount++;
        this.lastHttpStatus = httpStatus;
        this.lastErrorCode = errorCode;
        this.nextAttemptAt = nextAttemptAt;
        this.updatedAt = now;
    }

    public void markExhausted(Integer httpStatus, String errorCode, Instant now) {
        this.status = DeliveryStatus.EXHAUSTED;
        this.attemptCount++;
        this.lastHttpStatus = httpStatus;
        this.lastErrorCode = errorCode;
        this.nextAttemptAt = null;
        this.updatedAt = now;
    }

    public void markExhaustedWithoutHttpAttempt(String errorCode, Instant now) {
        this.status = DeliveryStatus.EXHAUSTED;
        this.lastErrorCode = errorCode;
        this.nextAttemptAt = null;
        this.updatedAt = now;
    }

    public void startReplay(int maxAttempts, Instant now) {
        this.replayGeneration++;
        this.attemptCount = 0;
        this.prepareRetryCount = 0;
        this.maxAttempts = Math.max(1, maxAttempts);
        this.status = DeliveryStatus.PENDING;
        this.lastErrorCode = null;
        this.lastHttpStatus = null;
        this.nextAttemptAt = now;
        this.updatedAt = now;
    }
}
