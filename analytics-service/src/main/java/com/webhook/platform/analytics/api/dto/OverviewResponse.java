package com.webhook.platform.analytics.api.dto;

import java.time.LocalDate;
import java.util.UUID;

public record OverviewResponse(
        LocalDate from,
        LocalDate to,
        UUID endpointId,
        long successCount,
        long failedCount,
        long exhaustedCount,
        Double successRate,
        Double averageLatencyMs) {
}
