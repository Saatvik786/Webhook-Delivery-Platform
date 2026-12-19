package com.webhook.platform.analytics.fact;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface DeliveryFactRepository extends JpaRepository<DeliveryFact, UUID> {

    Optional<DeliveryFact> findByMessageId(UUID messageId);

    List<DeliveryFact> findByTenantIdOrderByOccurredAtAsc(UUID tenantId);
}
