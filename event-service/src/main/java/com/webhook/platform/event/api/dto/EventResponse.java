package com.webhook.platform.event.api.dto;

import java.time.Instant;
import java.util.UUID;

import com.webhook.platform.event.ingest.StoredEvent;

public record EventResponse(UUID id, String eventType, String source, Instant createdAt) {

    public static EventResponse from(StoredEvent event) {
        return new EventResponse(event.getId(), event.getEventType(), event.getSource(), event.getCreatedAt());
    }
}
