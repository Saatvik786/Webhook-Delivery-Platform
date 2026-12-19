package com.webhook.platform.webhook.endpoint;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EndpointRepository extends JpaRepository<Endpoint, UUID> {

    Optional<Endpoint> findByIdAndTenantId(UUID id, UUID tenantId);

    Page<Endpoint> findByTenantIdAndStatusNot(UUID tenantId, EndpointStatus status, Pageable pageable);
}
