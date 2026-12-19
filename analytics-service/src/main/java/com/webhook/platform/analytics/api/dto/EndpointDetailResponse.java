package com.webhook.platform.analytics.api.dto;

import java.util.List;

public record EndpointDetailResponse(OverviewResponse overview, List<TimeseriesPoint> points) {
}
