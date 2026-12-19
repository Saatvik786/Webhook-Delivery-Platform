package com.webhook.platform.auth.outbox;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.webhook.platform.auth.tenant.Tenant;
import com.webhook.platform.common.amqp.AmqpNames;
import com.webhook.platform.common.amqp.MessageEnvelope;

@Component
public class OutboxWriter {

    private final OutboxEventRepository repository;
    private final ObjectMapper objectMapper;

    public OutboxWriter(OutboxEventRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    public void appendTenantCreated(Tenant tenant, String email, Instant now) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("tenantId", tenant.getId().toString());
        payload.put("email", email);
        payload.put("tenantName", tenant.getName());
        payload.put("tenantSlug", tenant.getSlug());
        UUID messageId = UUID.randomUUID();
        MessageEnvelope envelope =
                new MessageEnvelope(messageId, tenant.getId(), AmqpNames.TENANT_CREATED, now, payload);
        repository.save(new OutboxEvent(
                messageId, tenant.getId(), AmqpNames.TOPIC_EXCHANGE, AmqpNames.TENANT_CREATED, write(envelope), now));
    }

    private String write(MessageEnvelope envelope) {
        try {
            return objectMapper.writeValueAsString(envelope);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to serialize outbox envelope", ex);
        }
    }
}
