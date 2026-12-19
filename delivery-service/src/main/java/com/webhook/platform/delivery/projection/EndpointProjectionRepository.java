package com.webhook.platform.delivery.projection;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EndpointProjectionRepository extends JpaRepository<EndpointProjection, EndpointProjectionId> {

    Optional<EndpointProjection> findByTenantIdAndEndpointId(UUID tenantId, UUID endpointId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
            value = """
                    INSERT INTO endpoint_projections
                        (tenant_id, endpoint_id, config_version, secret_version, timeout_ms, max_retries, status, updated_at)
                    VALUES (:tenantId, :endpointId, 0, 0, 10000, 5, 'UNKNOWN', NOW())
                    ON CONFLICT (tenant_id, endpoint_id) DO NOTHING
                    """,
            nativeQuery = true)
    void insertIgnore(@Param("tenantId") UUID tenantId, @Param("endpointId") UUID endpointId);
}
