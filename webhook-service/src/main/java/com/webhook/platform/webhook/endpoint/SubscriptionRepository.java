package com.webhook.platform.webhook.endpoint;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SubscriptionRepository extends JpaRepository<Subscription, UUID> {

    List<Subscription> findByEndpointIdAndTenantIdOrderByEventTypeAsc(UUID endpointId, UUID tenantId);

    void deleteByEndpointIdAndTenantIdAndEventType(UUID endpointId, UUID tenantId, String eventType);
}
