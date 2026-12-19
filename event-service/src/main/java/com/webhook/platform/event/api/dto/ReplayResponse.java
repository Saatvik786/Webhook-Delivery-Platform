package com.webhook.platform.event.api.dto;

import java.util.UUID;

import com.webhook.platform.event.projection.ReplayCommand;

public record ReplayResponse(UUID replayId, UUID eventId, UUID endpointId) {

    public static ReplayResponse from(ReplayCommand command) {
        return new ReplayResponse(command.getId(), command.getEventId(), command.getEndpointId());
    }
}
