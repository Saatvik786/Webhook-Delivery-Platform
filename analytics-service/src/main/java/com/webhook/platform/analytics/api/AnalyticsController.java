package com.webhook.platform.analytics.api;

import java.time.LocalDate;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.webhook.platform.analytics.api.dto.EndpointDetailResponse;
import com.webhook.platform.analytics.api.dto.EndpointListResponse;
import com.webhook.platform.analytics.api.dto.OverviewResponse;
import com.webhook.platform.analytics.api.dto.TimeseriesResponse;
import com.webhook.platform.analytics.report.AnalyticsQueryService;

@RestController
@RequestMapping("/api/v1/analytics")
public class AnalyticsController {

    private final AnalyticsQueryService analyticsQueryService;

    public AnalyticsController(AnalyticsQueryService analyticsQueryService) {
        this.analyticsQueryService = analyticsQueryService;
    }

    @GetMapping("/overview")
    public OverviewResponse overview(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return analyticsQueryService.overview(from, to);
    }

    @GetMapping("/timeseries")
    public TimeseriesResponse timeseries(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return analyticsQueryService.timeseries(from, to);
    }

    @GetMapping("/endpoints")
    public EndpointListResponse endpoints(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return analyticsQueryService.endpoints(from, to);
    }

    @GetMapping("/endpoints/{endpointId}")
    public EndpointDetailResponse endpoint(
            @PathVariable UUID endpointId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return analyticsQueryService.endpoint(endpointId, from, to);
    }
}
