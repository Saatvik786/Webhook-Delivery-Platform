package com.webhook.platform.analytics.api.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record TimeseriesResponse(LocalDate from, LocalDate to, UUID endpointId, List<TimeseriesPoint> points) {
}
