package com.webhook.platform.event.projection;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

public class DeliveryRequestId implements Serializable {

    private UUID eventId;
    private UUID endpointId;
    private int replayGeneration;

    public DeliveryRequestId() {
    }

    public DeliveryRequestId(UUID eventId, UUID endpointId, int replayGeneration) {
        this.eventId = eventId;
        this.endpointId = endpointId;
        this.replayGeneration = replayGeneration;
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

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof DeliveryRequestId that)) {
            return false;
        }
        return replayGeneration == that.replayGeneration
                && Objects.equals(eventId, that.eventId)
                && Objects.equals(endpointId, that.endpointId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(eventId, endpointId, replayGeneration);
    }
}
