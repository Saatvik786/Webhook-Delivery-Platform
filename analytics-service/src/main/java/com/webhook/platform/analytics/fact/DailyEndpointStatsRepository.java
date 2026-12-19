package com.webhook.platform.analytics.fact;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DailyEndpointStatsRepository extends JpaRepository<DailyEndpointStats, DailyEndpointStatsId> {

    List<DailyEndpointStats> findByTenantIdAndDayBetweenOrderByDayAsc(
            UUID tenantId, LocalDate from, LocalDate to);

    List<DailyEndpointStats> findByTenantIdAndEndpointIdAndDayBetweenOrderByDayAsc(
            UUID tenantId, UUID endpointId, LocalDate from, LocalDate to);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
            value =
                    """
                    INSERT INTO daily_endpoint_stats (
                        tenant_id, endpoint_id, day, success_count, failed_count, exhausted_count,
                        latency_sum_ms, latency_count, updated_at)
                    VALUES (
                        :tenantId, :endpointId, :day, :successCount, :failedCount, :exhaustedCount,
                        :latencySumMs, :latencyCount, :updatedAt)
                    ON CONFLICT (tenant_id, endpoint_id, day) DO UPDATE SET
                        success_count = daily_endpoint_stats.success_count + EXCLUDED.success_count,
                        failed_count = daily_endpoint_stats.failed_count + EXCLUDED.failed_count,
                        exhausted_count = daily_endpoint_stats.exhausted_count + EXCLUDED.exhausted_count,
                        latency_sum_ms = daily_endpoint_stats.latency_sum_ms + EXCLUDED.latency_sum_ms,
                        latency_count = daily_endpoint_stats.latency_count + EXCLUDED.latency_count,
                        updated_at = EXCLUDED.updated_at
                    """,
            nativeQuery = true)
    int increment(
            @Param("tenantId") UUID tenantId,
            @Param("endpointId") UUID endpointId,
            @Param("day") LocalDate day,
            @Param("successCount") long successCount,
            @Param("failedCount") long failedCount,
            @Param("exhaustedCount") long exhaustedCount,
            @Param("latencySumMs") long latencySumMs,
            @Param("latencyCount") long latencyCount,
            @Param("updatedAt") Instant updatedAt);
}
