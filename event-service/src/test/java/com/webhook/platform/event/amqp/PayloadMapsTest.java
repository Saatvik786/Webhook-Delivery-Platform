package com.webhook.platform.event.amqp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class PayloadMapsTest {

    @Test
    void readsUuidLongAndOptionalFields() {
        UUID id = UUID.randomUUID();
        Map<String, Object> payload = Map.of(
                "endpointId", id.toString(),
                "configVersion", 7,
                "attemptCount", 3,
                "lastErrorCode", "TIMEOUT");

        assertThat(PayloadMaps.requireUuid(payload, "endpointId")).isEqualTo(id);
        assertThat(PayloadMaps.requireLong(payload, "configVersion")).isEqualTo(7L);
        assertThat(PayloadMaps.optionalInt(payload, "attemptCount")).isEqualTo(3);
        assertThat(PayloadMaps.optionalString(payload, "lastErrorCode")).isEqualTo("TIMEOUT");
        assertThat(PayloadMaps.optionalInt(payload, "missing")).isNull();
    }

    @Test
    void requireStringRejectsMissing() {
        assertThatThrownBy(() -> PayloadMaps.requireString(Map.of(), "eventType"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("eventType");
    }
}
