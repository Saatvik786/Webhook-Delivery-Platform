package com.webhook.platform.event.projection;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ReplayCommandRepository extends JpaRepository<ReplayCommand, UUID> {

    Optional<ReplayCommand> findByTenantIdAndIdempotencyKey(UUID tenantId, String idempotencyKey);
}
