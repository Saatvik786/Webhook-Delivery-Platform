package com.webhook.platform.event.ingest;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StoredEventRepository extends JpaRepository<StoredEvent, UUID> {

    Optional<StoredEvent> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<StoredEvent> findByTenantIdAndIdempotencyKey(UUID tenantId, String idempotencyKey);

    Page<StoredEvent> findByTenantIdOrderByCreatedAtDesc(UUID tenantId, Pageable pageable);
}
