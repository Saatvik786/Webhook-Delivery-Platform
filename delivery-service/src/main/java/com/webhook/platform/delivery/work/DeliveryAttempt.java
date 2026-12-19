package com.webhook.platform.delivery.work;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "delivery_attempts")
public class DeliveryAttempt {

    @Id
    private UUID id;

    @Column(name = "delivery_id", nullable = false)
    private UUID deliveryId;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "replay_generation", nullable = false)
    private int replayGeneration;

    @Column(name = "attempt_no", nullable = false)
    private int attemptNo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private AttemptStatus status;

    @Column(name = "worker_id", nullable = false)
    private UUID workerId;

    @Column(name = "lease_token", nullable = false)
    private UUID leaseToken;

    @Column(name = "lease_expires_at", nullable = false)
    private Instant leaseExpiresAt;

    @Column(name = "http_status")
    private Integer httpStatus;

    @Column(name = "latency_ms")
    private Integer latencyMs;

    @Column(name = "error_code", length = 64)
    private String errorCode;

    @Column(name = "error_message_sanitized", length = 500)
    private String errorMessageSanitized;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    protected DeliveryAttempt() {
    }

    public DeliveryAttempt(
            UUID id,
            UUID deliveryId,
            UUID tenantId,
            int replayGeneration,
            int attemptNo,
            UUID workerId,
            UUID leaseToken,
            Instant leaseExpiresAt,
            Instant startedAt) {
        this.id = id;
        this.deliveryId = deliveryId;
        this.tenantId = tenantId;
        this.replayGeneration = replayGeneration;
        this.attemptNo = attemptNo;
        this.status = AttemptStatus.STARTED;
        this.workerId = workerId;
        this.leaseToken = leaseToken;
        this.leaseExpiresAt = leaseExpiresAt;
        this.startedAt = startedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getDeliveryId() {
        return deliveryId;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public int getReplayGeneration() {
        return replayGeneration;
    }

    public int getAttemptNo() {
        return attemptNo;
    }

    public AttemptStatus getStatus() {
        return status;
    }

    public UUID getWorkerId() {
        return workerId;
    }

    public UUID getLeaseToken() {
        return leaseToken;
    }

    public Instant getLeaseExpiresAt() {
        return leaseExpiresAt;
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

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getFinishedAt() {
        return finishedAt;
    }
}
