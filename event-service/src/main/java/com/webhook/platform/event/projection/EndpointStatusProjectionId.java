package com.webhook.platform.event.projection;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

public class EndpointStatusProjectionId implements Serializable {

    private UUID tenantId;
    private UUID endpointId;

    public EndpointStatusProjectionId() {
    }

    public EndpointStatusProjectionId(UUID tenantId, UUID endpointId) {
        this.tenantId = tenantId;
        this.endpointId = endpointId;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getEndpointId() {
        return endpointId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof EndpointStatusProjectionId that)) {
            return false;
        }
        return Objects.equals(tenantId, that.tenantId) && Objects.equals(endpointId, that.endpointId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(tenantId, endpointId);
    }
}
