package com.webhook.platform.notification.log;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationLogRepository extends JpaRepository<NotificationLog, UUID> {

    Optional<NotificationLog> findByTenantIdAndEventIdAndEndpointIdAndReplayGeneration(
            UUID tenantId, UUID eventId, UUID endpointId, int replayGeneration);

    List<NotificationLog> findByTenantIdOrderByCreatedAtAsc(UUID tenantId);

    boolean existsByTenantIdAndEventIdAndEndpointIdAndReplayGeneration(
            UUID tenantId, UUID eventId, UUID endpointId, int replayGeneration);
}
