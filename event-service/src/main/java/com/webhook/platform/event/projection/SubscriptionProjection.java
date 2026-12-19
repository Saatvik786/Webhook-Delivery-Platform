package com.webhook.platform.event.projection;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

@Entity
@Table(name = "subscription_projections")
@IdClass(SubscriptionProjectionId.class)
public class SubscriptionProjection {

    @Id
    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Id
    @Column(name = "endpoint_id", nullable = false)
    private UUID endpointId;

    @Id
    @Column(name = "event_type", nullable = false, length = 200)
    private String eventType;

    @Column(name = "subscription_version", nullable = false)
    private long subscriptionVersion;

    @Column(nullable = false)
    private boolean deleted;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected SubscriptionProjection() {
    }

    public SubscriptionProjection(
            UUID tenantId,
            UUID endpointId,
            String eventType,
            long subscriptionVersion,
            boolean deleted,
            Instant updatedAt) {
        this.tenantId = tenantId;
        this.endpointId = endpointId;
        this.eventType = eventType;
        this.subscriptionVersion = subscriptionVersion;
        this.deleted = deleted;
        this.updatedAt = updatedAt;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getEndpointId() {
        return endpointId;
    }

    public String getEventType() {
        return eventType;
    }

    public long getSubscriptionVersion() {
        return subscriptionVersion;
    }

    public boolean isDeleted() {
        return deleted;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void apply(long subscriptionVersion, boolean deleted, Instant updatedAt) {
        this.subscriptionVersion = subscriptionVersion;
        this.deleted = deleted;
        this.updatedAt = updatedAt;
    }
}
