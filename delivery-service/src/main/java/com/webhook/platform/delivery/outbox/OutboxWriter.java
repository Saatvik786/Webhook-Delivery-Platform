package com.webhook.platform.delivery.outbox;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.webhook.platform.common.amqp.AmqpNames;
import com.webhook.platform.common.amqp.MessageEnvelope;
import com.webhook.platform.delivery.http.AttemptBackoff;
import com.webhook.platform.delivery.work.Delivery;

@Component
public class OutboxWriter {

    private final OutboxEventRepository repository;
    private final ObjectMapper objectMapper;

    public OutboxWriter(OutboxEventRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    public void appendSucceeded(Delivery delivery, Instant now) {
        appendSucceeded(delivery, null, now);
    }

    public void appendSucceeded(Delivery delivery, Integer latencyMs, Instant now) {
        appendOutcome(delivery, AmqpNames.DELIVERY_SUCCEEDED, latencyMs, now);
    }

    public void appendFailed(Delivery delivery, Instant now) {
        appendFailed(delivery, null, now);
    }

    public void appendFailed(Delivery delivery, Integer latencyMs, Instant now) {
        appendOutcome(delivery, AmqpNames.DELIVERY_FAILED, latencyMs, now);
    }

    public void appendExhausted(Delivery delivery, Instant now) {
        appendExhausted(delivery, null, now);
    }

    public void appendExhausted(Delivery delivery, Integer latencyMs, Instant now) {
        appendOutcome(delivery, AmqpNames.DELIVERY_EXHAUSTED, latencyMs, now);
    }

    public void appendWakeup(Delivery delivery, int delayMs, Instant now) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("deliveryId", delivery.getId().toString());
        payload.put("tenantId", delivery.getTenantId().toString());
        append(delivery.getTenantId(), "", AttemptBackoff.retryQueue(delayMs), AmqpNames.DELIVERY_WAKEUP, payload, now);
    }

    public void appendImmediateWakeup(Delivery delivery, Instant now) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("deliveryId", delivery.getId().toString());
        payload.put("tenantId", delivery.getTenantId().toString());
        append(
                delivery.getTenantId(),
                "",
                AmqpNames.DELIVERY_WORK_QUEUE,
                AmqpNames.DELIVERY_WAKEUP,
                payload,
                now);
    }

    private void appendOutcome(Delivery delivery, String type, Integer latencyMs, Instant now) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("eventId", delivery.getEventId().toString());
        payload.put("endpointId", delivery.getEndpointId().toString());
        payload.put("replayGeneration", delivery.getReplayGeneration());
        payload.put("attemptCount", delivery.getAttemptCount());
        payload.put("lastHttpStatus", delivery.getLastHttpStatus());
        payload.put("lastErrorCode", delivery.getLastErrorCode());
        payload.put("lastLatencyMs", latencyMs);
        append(delivery.getTenantId(), AmqpNames.TOPIC_EXCHANGE, type, type, payload, now);
    }

    private void append(
            UUID tenantId, String exchange, String routingKey, String envelopeType, Map<String, Object> payload, Instant now) {
        UUID messageId = UUID.randomUUID();
        MessageEnvelope envelope = new MessageEnvelope(messageId, tenantId, envelopeType, now, payload);
        repository.save(new OutboxEvent(messageId, tenantId, exchange, routingKey, write(envelope), now));
    }

    private String write(MessageEnvelope envelope) {
        try {
            return objectMapper.writeValueAsString(envelope);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to serialize outbox envelope", ex);
        }
    }
}
