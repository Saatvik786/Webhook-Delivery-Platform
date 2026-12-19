package com.webhook.platform.notification.contact;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface TenantContactRepository extends JpaRepository<TenantContact, UUID> {

    Optional<TenantContact> findByTenantId(UUID tenantId);
}
