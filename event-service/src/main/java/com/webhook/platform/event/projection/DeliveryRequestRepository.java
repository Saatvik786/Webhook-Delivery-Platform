package com.webhook.platform.event.projection;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DeliveryRequestRepository extends JpaRepository<DeliveryRequest, DeliveryRequestId> {

    boolean existsByEventIdAndTenantIdAndEndpointId(UUID eventId, UUID tenantId, UUID endpointId);

    @Query("""
            select distinct d.endpointId
            from DeliveryRequest d
            where d.eventId = :eventId and d.tenantId = :tenantId
            """)
    List<UUID> findEndpointIdsByEventIdAndTenantId(@Param("eventId") UUID eventId, @Param("tenantId") UUID tenantId);
}
