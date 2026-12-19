package com.webhook.platform.analytics.api.dto;

import java.time.LocalDate;

public record TimeseriesPoint(
        LocalDate day,
        long successCount,
        long failedCount,
        long exhaustedCount,
        Double averageLatencyMs) {
}
