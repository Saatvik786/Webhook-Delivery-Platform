package com.webhook.platform.event.projection;

import org.springframework.data.jpa.repository.JpaRepository;

public interface EndpointStatusProjectionRepository
        extends JpaRepository<EndpointStatusProjection, EndpointStatusProjectionId> {
}
