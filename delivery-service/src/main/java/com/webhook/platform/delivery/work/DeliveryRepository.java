package com.webhook.platform.delivery.work;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DeliveryRepository extends JpaRepository<Delivery, UUID> {

    Optional<Delivery> findByTenantIdAndEventIdAndEndpointId(UUID tenantId, UUID eventId, UUID endpointId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from Delivery d where d.id = :id")
    Optional<Delivery> findByIdForUpdate(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from Delivery d where d.tenantId = :tenantId and d.id = :id")
    Optional<Delivery> findByIdAndTenantIdForUpdate(@Param("id") UUID id, @Param("tenantId") UUID tenantId);

    @Query("""
            select d from Delivery d
            where d.status in ('PENDING', 'RETRYING')
              and d.nextAttemptAt is not null
              and d.nextAttemptAt <= :now
            order by d.nextAttemptAt asc
            """)
    List<Delivery> findDueWakeups(@Param("now") Instant now, Pageable pageable);
}
