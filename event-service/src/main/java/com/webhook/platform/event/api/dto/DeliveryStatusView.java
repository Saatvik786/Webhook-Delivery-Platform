package com.webhook.platform.event.api.dto;

import java.util.UUID;

import com.webhook.platform.event.projection.DeliveryStatusProjection;

public record DeliveryStatusView(
        UUID endpointId,
        int replayGeneration,
        String status,
        int attemptCount,
        Integer lastHttpStatus,
        String lastErrorCode) {

    public static DeliveryStatusView from(DeliveryStatusProjection projection) {
        return new DeliveryStatusView(
                projection.getEndpointId(),
                projection.getReplayGeneration(),
                projection.getStatus(),
                projection.getAttemptCount(),
                projection.getLastHttpStatus(),
                projection.getLastErrorCode());
    }
}
