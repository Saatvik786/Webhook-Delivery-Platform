package com.webhook.platform.analytics.report;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.webhook.platform.analytics.api.DateRange;
import com.webhook.platform.analytics.api.dto.EndpointDetailResponse;
import com.webhook.platform.analytics.api.dto.EndpointListResponse;
import com.webhook.platform.analytics.api.dto.EndpointStatsResponse;
import com.webhook.platform.analytics.api.dto.OverviewResponse;
import com.webhook.platform.analytics.api.dto.TimeseriesPoint;
import com.webhook.platform.analytics.api.dto.TimeseriesResponse;
import com.webhook.platform.analytics.fact.DailyEndpointStats;
import com.webhook.platform.analytics.fact.DailyEndpointStatsRepository;
import com.webhook.platform.common.security.TenantContextHolder;

@Service
public class AnalyticsQueryService {

    private final DailyEndpointStatsRepository dailyEndpointStatsRepository;

    public AnalyticsQueryService(DailyEndpointStatsRepository dailyEndpointStatsRepository) {
        this.dailyEndpointStatsRepository = dailyEndpointStatsRepository;
    }

    @Transactional(readOnly = true)
    public OverviewResponse overview(LocalDate from, LocalDate to) {
        DateRange range = DateRange.of(from, to);
        UUID tenantId = TenantContextHolder.require().tenantId();
        return overviewOf(range, null, rows(tenantId, range, null));
    }

    @Transactional(readOnly = true)
    public TimeseriesResponse timeseries(LocalDate from, LocalDate to) {
        DateRange range = DateRange.of(from, to);
        UUID tenantId = TenantContextHolder.require().tenantId();
        return new TimeseriesResponse(range.from(), range.to(), null, points(range, rows(tenantId, range, null)));
    }

    @Transactional(readOnly = true)
    public EndpointListResponse endpoints(LocalDate from, LocalDate to) {
        DateRange range = DateRange.of(from, to);
        UUID tenantId = TenantContextHolder.require().tenantId();
        Map<UUID, Totals> byEndpoint = new LinkedHashMap<>();
        for (DailyEndpointStats row : rows(tenantId, range, null)) {
            byEndpoint.computeIfAbsent(row.getEndpointId(), id -> new Totals()).add(row);
        }
        List<EndpointStatsResponse> items = byEndpoint.entrySet().stream()
                .sorted(Map.Entry.comparingByKey(Comparator.comparing(UUID::toString)))
                .map(entry -> entry.getValue().toEndpoint(entry.getKey()))
                .toList();
        return new EndpointListResponse(range.from(), range.to(), items);
    }

    @Transactional(readOnly = true)
    public EndpointDetailResponse endpoint(UUID endpointId, LocalDate from, LocalDate to) {
        DateRange range = DateRange.of(from, to);
        UUID tenantId = TenantContextHolder.require().tenantId();
        List<DailyEndpointStats> rows = rows(tenantId, range, endpointId);
        return new EndpointDetailResponse(overviewOf(range, endpointId, rows), points(range, rows));
    }

    private List<DailyEndpointStats> rows(UUID tenantId, DateRange range, UUID endpointId) {
        if (endpointId == null) {
            return dailyEndpointStatsRepository.findByTenantIdAndDayBetweenOrderByDayAsc(
                    tenantId, range.from(), range.to());
        }
        return dailyEndpointStatsRepository.findByTenantIdAndEndpointIdAndDayBetweenOrderByDayAsc(
                tenantId, endpointId, range.from(), range.to());
    }

    private static OverviewResponse overviewOf(DateRange range, UUID endpointId, List<DailyEndpointStats> rows) {
        Totals totals = new Totals();
        for (DailyEndpointStats row : rows) {
            totals.add(row);
        }
        return totals.toOverview(range, endpointId);
    }

    private static List<TimeseriesPoint> points(DateRange range, List<DailyEndpointStats> rows) {
        Map<LocalDate, Totals> byDay = new LinkedHashMap<>();
        for (DailyEndpointStats row : rows) {
            byDay.computeIfAbsent(row.getDay(), day -> new Totals()).add(row);
        }
        List<TimeseriesPoint> points = new ArrayList<>();
        for (LocalDate day = range.from(); !day.isAfter(range.to()); day = day.plusDays(1)) {
            Totals totals = byDay.getOrDefault(day, Totals.EMPTY);
            points.add(totals.toPoint(day));
        }
        return points;
    }

    private static final class Totals {
        private static final Totals EMPTY = new Totals();

        private long successCount;
        private long failedCount;
        private long exhaustedCount;
        private long latencySumMs;
        private long latencyCount;

        private void add(DailyEndpointStats row) {
            successCount += row.getSuccessCount();
            failedCount += row.getFailedCount();
            exhaustedCount += row.getExhaustedCount();
            latencySumMs += row.getLatencySumMs();
            latencyCount += row.getLatencyCount();
        }

        private OverviewResponse toOverview(DateRange range, UUID endpointId) {
            return new OverviewResponse(
                    range.from(),
                    range.to(),
                    endpointId,
                    successCount,
                    failedCount,
                    exhaustedCount,
                    successRate(),
                    averageLatencyMs());
        }

        private EndpointStatsResponse toEndpoint(UUID endpointId) {
            return new EndpointStatsResponse(
                    endpointId, successCount, failedCount, exhaustedCount, successRate(), averageLatencyMs());
        }

        private TimeseriesPoint toPoint(LocalDate day) {
            return new TimeseriesPoint(day, successCount, failedCount, exhaustedCount, averageLatencyMs());
        }

        private Double successRate() {
            long terminal = successCount + exhaustedCount;
            if (terminal == 0) {
                return 0.0;
            }
            return (double) successCount / terminal;
        }

        private Double averageLatencyMs() {
            if (latencyCount == 0) {
                return null;
            }
            return (double) latencySumMs / latencyCount;
        }
    }
}
