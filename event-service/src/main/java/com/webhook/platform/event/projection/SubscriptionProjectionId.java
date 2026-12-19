package com.webhook.platform.event.projection;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

public class SubscriptionProjectionId implements Serializable {

    private UUID tenantId;
    private UUID endpointId;
    private String eventType;

    public SubscriptionProjectionId() {
    }

    public SubscriptionProjectionId(UUID tenantId, UUID endpointId, String eventType) {
        this.tenantId = tenantId;
        this.endpointId = endpointId;
        this.eventType = eventType;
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

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof SubscriptionProjectionId that)) {
            return false;
        }
        return Objects.equals(tenantId, that.tenantId)
                && Objects.equals(endpointId, that.endpointId)
                && Objects.equals(eventType, that.eventType);
    }

    @Override
    public int hashCode() {
        return Objects.hash(tenantId, endpointId, eventType);
    }
}
