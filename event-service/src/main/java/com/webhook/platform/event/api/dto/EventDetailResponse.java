package com.webhook.platform.event.api.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.webhook.platform.event.ingest.StoredEvent;

public record EventDetailResponse(
        UUID id,
        String eventType,
        String source,
        Instant createdAt,
        Map<String, Object> payload,
        List<DeliveryStatusView> deliveries) {

    public static EventDetailResponse from(StoredEvent event, List<DeliveryStatusView> deliveries) {
        return new EventDetailResponse(
                event.getId(),
                event.getEventType(),
                event.getSource(),
                event.getCreatedAt(),
                event.getPayload(),
                deliveries);
    }
}
