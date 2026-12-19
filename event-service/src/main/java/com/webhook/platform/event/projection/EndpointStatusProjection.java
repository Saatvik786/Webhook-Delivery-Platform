package com.webhook.platform.event.projection;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

@Entity
@Table(name = "endpoint_status_projections")
@IdClass(EndpointStatusProjectionId.class)
public class EndpointStatusProjection {

    public static final String ACTIVE = "ACTIVE";

    @Id
    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Id
    @Column(name = "endpoint_id", nullable = false)
    private UUID endpointId;

    @Column(nullable = false, length = 32)
    private String status;

    @Column(name = "config_version", nullable = false)
    private long configVersion;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected EndpointStatusProjection() {
    }

    public EndpointStatusProjection(UUID tenantId, UUID endpointId, String status, long configVersion, Instant updatedAt) {
        this.tenantId = tenantId;
        this.endpointId = endpointId;
        this.status = status;
        this.configVersion = configVersion;
        this.updatedAt = updatedAt;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getEndpointId() {
        return endpointId;
    }

    public String getStatus() {
        return status;
    }

    public long getConfigVersion() {
        return configVersion;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void apply(String status, long configVersion, Instant updatedAt) {
        this.status = status;
        this.configVersion = configVersion;
        this.updatedAt = updatedAt;
    }
}
