package com.webhook.platform.event.amqp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.webhook.platform.common.amqp.MessageEnvelope;

class EnvelopeParserTest {

    private final ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    private final EnvelopeParser parser = new EnvelopeParser(objectMapper);

    @Test
    void parsesValidEnvelope() throws Exception {
        UUID messageId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        MessageEnvelope envelope =
                new MessageEnvelope(messageId, tenantId, "subscription.upserted", Instant.now(), Map.of("k", "v"));
        MessageEnvelope parsed = parser.parseOrReject(objectMapper.writeValueAsBytes(envelope));
        assertThat(parsed.messageId()).isEqualTo(messageId);
        assertThat(parsed.tenantId()).isEqualTo(tenantId);
        assertThat(parsed.type()).isEqualTo("subscription.upserted");
    }

    @Test
    void rejectsMissingTenantId() {
        String json =
                """
                {"messageId":"%s","tenantId":null,"type":"subscription.upserted","occurredAt":"2026-01-01T00:00:00Z","payload":{}}
                """
                        .formatted(UUID.randomUUID());
        assertThatThrownBy(() -> parser.parseOrReject(json.getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
    }
}
