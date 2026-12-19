package com.webhook.platform.event.projection;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

@Entity
@Table(name = "delivery_requests")
@IdClass(DeliveryRequestId.class)
public class DeliveryRequest {

    @Id
    @Column(name = "event_id", nullable = false)
    private UUID eventId;

    @Id
    @Column(name = "endpoint_id", nullable = false)
    private UUID endpointId;

    @Id
    @Column(name = "replay_generation", nullable = false)
    private int replayGeneration;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected DeliveryRequest() {
    }

    public DeliveryRequest(UUID eventId, UUID endpointId, int replayGeneration, UUID tenantId, Instant createdAt) {
        this.eventId = eventId;
        this.endpointId = endpointId;
        this.replayGeneration = replayGeneration;
        this.tenantId = tenantId;
        this.createdAt = createdAt;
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

    public UUID getTenantId() {
        return tenantId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
