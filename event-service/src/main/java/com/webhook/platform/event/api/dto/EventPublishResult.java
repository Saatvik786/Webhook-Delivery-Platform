package com.webhook.platform.event.api.dto;

public record EventPublishResult(boolean created, EventResponse body) {
}
