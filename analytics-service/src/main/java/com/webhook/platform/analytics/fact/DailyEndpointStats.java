package com.webhook.platform.analytics.fact;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

@Entity
@Table(name = "daily_endpoint_stats")
@IdClass(DailyEndpointStatsId.class)
public class DailyEndpointStats {

    @Id
    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Id
    @Column(name = "endpoint_id", nullable = false)
    private UUID endpointId;

    @Id
    @Column(nullable = false)
    private LocalDate day;

    @Column(name = "success_count", nullable = false)
    private long successCount;

    @Column(name = "failed_count", nullable = false)
    private long failedCount;

    @Column(name = "exhausted_count", nullable = false)
    private long exhaustedCount;

    @Column(name = "latency_sum_ms", nullable = false)
    private long latencySumMs;

    @Column(name = "latency_count", nullable = false)
    private long latencyCount;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected DailyEndpointStats() {
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getEndpointId() {
        return endpointId;
    }

    public LocalDate getDay() {
        return day;
    }

    public long getSuccessCount() {
        return successCount;
    }

    public long getFailedCount() {
        return failedCount;
    }

    public long getExhaustedCount() {
        return exhaustedCount;
    }

    public long getLatencySumMs() {
        return latencySumMs;
    }

    public long getLatencyCount() {
        return latencyCount;
    }
}
