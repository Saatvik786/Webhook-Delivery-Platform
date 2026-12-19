package com.webhook.platform.webhook.endpoint.dto;

import java.util.List;
import java.util.UUID;

public record SubscriptionResponse(UUID endpointId, List<String> eventTypes, long subscriptionVersion) {
}
