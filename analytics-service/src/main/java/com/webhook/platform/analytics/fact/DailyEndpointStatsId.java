package com.webhook.platform.analytics.fact;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

public class DailyEndpointStatsId implements Serializable {

    private UUID tenantId;
    private UUID endpointId;
    private LocalDate day;

    public DailyEndpointStatsId() {
    }

    public DailyEndpointStatsId(UUID tenantId, UUID endpointId, LocalDate day) {
        this.tenantId = tenantId;
        this.endpointId = endpointId;
        this.day = day;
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

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof DailyEndpointStatsId that)) {
            return false;
        }
        return Objects.equals(tenantId, that.tenantId)
                && Objects.equals(endpointId, that.endpointId)
                && Objects.equals(day, that.day);
    }

    @Override
    public int hashCode() {
        return Objects.hash(tenantId, endpointId, day);
    }
}
