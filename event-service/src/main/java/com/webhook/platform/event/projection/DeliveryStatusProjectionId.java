package com.webhook.platform.event.projection;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

public class DeliveryStatusProjectionId implements Serializable {

    private UUID tenantId;
    private UUID eventId;
    private UUID endpointId;

    public DeliveryStatusProjectionId() {
    }

    public DeliveryStatusProjectionId(UUID tenantId, UUID eventId, UUID endpointId) {
        this.tenantId = tenantId;
        this.eventId = eventId;
        this.endpointId = endpointId;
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

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof DeliveryStatusProjectionId that)) {
            return false;
        }
        return Objects.equals(tenantId, that.tenantId)
                && Objects.equals(eventId, that.eventId)
                && Objects.equals(endpointId, that.endpointId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(tenantId, eventId, endpointId);
    }
}
