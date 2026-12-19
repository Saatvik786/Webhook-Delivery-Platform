package com.webhook.platform.webhook.endpoint.dto;

import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.webhook.platform.webhook.endpoint.Endpoint;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record EndpointResponse(
        UUID id,
        UUID tenantId,
        String url,
        String description,
        String status,
        int timeoutMs,
        int maxRetries,
        long configVersion,
        long secretVersion,
        long subscriptionVersion,
        Instant createdAt,
        Instant updatedAt,
        String signingSecret) {

    public static EndpointResponse from(Endpoint endpoint) {
        return from(endpoint, null);
    }

    public static EndpointResponse from(Endpoint endpoint, String signingSecret) {
        return new EndpointResponse(
                endpoint.getId(),
                endpoint.getTenantId(),
                endpoint.getUrl(),
                endpoint.getDescription(),
                endpoint.getStatus().name(),
                endpoint.getTimeoutMs(),
                endpoint.getMaxRetries(),
                endpoint.getConfigVersion(),
                endpoint.getSecretVersion(),
                endpoint.getSubscriptionVersion(),
                endpoint.getCreatedAt(),
                endpoint.getUpdatedAt(),
                signingSecret);
    }
}
