package com.webhook.platform.analytics.api.dto;

import java.time.LocalDate;
import java.util.List;

public record EndpointListResponse(LocalDate from, LocalDate to, List<EndpointStatsResponse> items) {
}
