package com.webhook.platform.webhook.outbox;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.webhook.platform.common.amqp.AmqpNames;
import com.webhook.platform.common.amqp.MessageEnvelope;
import com.webhook.platform.webhook.endpoint.Endpoint;
import com.webhook.platform.webhook.endpoint.EndpointStatus;

@Component
public class OutboxWriter {

    private final OutboxEventRepository repository;
    private final ObjectMapper objectMapper;

    public OutboxWriter(OutboxEventRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    public void appendEndpointUpserted(Endpoint endpoint, Instant now) {
        Map<String, Object> payload = configPayload(endpoint);
        append(endpoint.getTenantId(), AmqpNames.TOPIC_EXCHANGE, AmqpNames.ENDPOINT_UPSERTED, payload, now);
    }

    public void appendEndpointDeleted(Endpoint endpoint, Instant now) {
        Map<String, Object> payload = configPayload(endpoint);
        append(endpoint.getTenantId(), AmqpNames.TOPIC_EXCHANGE, AmqpNames.ENDPOINT_DELETED, payload, now);
    }

    public void appendSecretProjected(Endpoint endpoint, Instant now) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("endpointId", endpoint.getId().toString());
        payload.put("tenantId", endpoint.getTenantId().toString());
        payload.put("secretCiphertext", b64(endpoint.encryptedSecret().ciphertext()));
        payload.put("secretIv", b64(endpoint.encryptedSecret().iv()));
        payload.put("secretTag", b64(endpoint.encryptedSecret().tag()));
        payload.put("keyVersion", endpoint.getKeyVersion());
        payload.put("secretVersion", endpoint.getSecretVersion());
        append(endpoint.getTenantId(), AmqpNames.SECRETS_EXCHANGE, AmqpNames.ENDPOINT_SECRET_PROJECTED, payload, now);
    }

    public void appendSubscriptionUpserted(Endpoint endpoint, String eventType, Instant now) {
        append(endpoint.getTenantId(), AmqpNames.TOPIC_EXCHANGE, AmqpNames.SUBSCRIPTION_UPSERTED,
                subscriptionPayload(endpoint, eventType), now);
    }

    public void appendSubscriptionDeleted(Endpoint endpoint, String eventType, Instant now) {
        append(endpoint.getTenantId(), AmqpNames.TOPIC_EXCHANGE, AmqpNames.SUBSCRIPTION_DELETED,
                subscriptionPayload(endpoint, eventType), now);
    }

    private void append(UUID tenantId, String exchange, String routingKey, Map<String, Object> payload, Instant now) {
        UUID messageId = UUID.randomUUID();
        MessageEnvelope envelope = new MessageEnvelope(messageId, tenantId, routingKey, now, payload);
        repository.save(new OutboxEvent(messageId, tenantId, exchange, routingKey, write(envelope), now));
    }

    private static Map<String, Object> configPayload(Endpoint endpoint) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("endpointId", endpoint.getId().toString());
        payload.put("tenantId", endpoint.getTenantId().toString());
        payload.put("url", endpoint.getUrl());
        payload.put("description", endpoint.getDescription());
        payload.put("status", endpoint.getStatus() == null ? EndpointStatus.ACTIVE.name() : endpoint.getStatus().name());
        payload.put("timeoutMs", endpoint.getTimeoutMs());
        payload.put("maxRetries", endpoint.getMaxRetries());
        payload.put("configVersion", endpoint.getConfigVersion());
        return payload;
    }

    private static Map<String, Object> subscriptionPayload(Endpoint endpoint, String eventType) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("endpointId", endpoint.getId().toString());
        payload.put("tenantId", endpoint.getTenantId().toString());
        payload.put("eventType", eventType);
        payload.put("subscriptionVersion", endpoint.getSubscriptionVersion());
        return payload;
    }

    private String write(MessageEnvelope envelope) {
        try {
            return objectMapper.writeValueAsString(envelope);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to serialize outbox envelope", ex);
        }
    }

    private static String b64(byte[] bytes) {
        return java.util.Base64.getEncoder().encodeToString(bytes);
    }
}
