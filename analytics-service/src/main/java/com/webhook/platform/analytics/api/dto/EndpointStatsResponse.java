package com.webhook.platform.analytics.api.dto;

import java.util.UUID;

public record EndpointStatsResponse(
        UUID endpointId,
        long successCount,
        long failedCount,
        long exhaustedCount,
        Double successRate,
        Double averageLatencyMs) {
}
