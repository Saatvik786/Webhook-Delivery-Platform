package com.webhook.platform.webhook.endpoint.dto;

import java.util.List;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ReplaceSubscriptionsRequest(@NotNull List<@Size(max = 200) String> eventTypes) {
}
