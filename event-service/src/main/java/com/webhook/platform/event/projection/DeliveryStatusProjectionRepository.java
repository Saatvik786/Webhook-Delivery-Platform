package com.webhook.platform.event.projection;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface DeliveryStatusProjectionRepository
        extends JpaRepository<DeliveryStatusProjection, DeliveryStatusProjectionId> {

    List<DeliveryStatusProjection> findByTenantIdAndEventIdOrderByEndpointIdAsc(UUID tenantId, UUID eventId);
}
