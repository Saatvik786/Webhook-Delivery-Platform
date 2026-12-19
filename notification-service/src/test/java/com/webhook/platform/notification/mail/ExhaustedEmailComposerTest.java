package com.webhook.platform.notification.mail;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;

class ExhaustedEmailComposerTest {

    @Test
    void bodyContainsStatusFieldsAndOmitsPayload() {
        UUID tenantId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        UUID endpointId = UUID.randomUUID();
        String body = ExhaustedEmailComposer.body(tenantId, eventId, endpointId, 2, 5, 500, "TIMEOUT");
        assertThat(body)
                .contains(tenantId.toString())
                .contains(eventId.toString())
                .contains(endpointId.toString())
                .contains("replayGeneration: 2")
                .contains("TIMEOUT")
                .doesNotContain("payload")
                .doesNotContain("secret")
                .doesNotContain("orderId");
    }
}
