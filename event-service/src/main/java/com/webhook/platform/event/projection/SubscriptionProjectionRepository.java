package com.webhook.platform.event.projection;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SubscriptionProjectionRepository
        extends JpaRepository<SubscriptionProjection, SubscriptionProjectionId> {

    @Query("""
            select s.endpointId
            from SubscriptionProjection s, EndpointStatusProjection e
            where s.tenantId = :tenantId
              and s.eventType = :eventType
              and s.deleted = false
              and e.tenantId = s.tenantId
              and e.endpointId = s.endpointId
              and e.status = 'ACTIVE'
            """)
    List<UUID> findMatchingEndpointIds(@Param("tenantId") UUID tenantId, @Param("eventType") String eventType);
}
