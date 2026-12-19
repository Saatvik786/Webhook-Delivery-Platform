package com.webhook.platform.event.outbox;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.webhook.platform.common.amqp.AmqpNames;
import com.webhook.platform.common.amqp.MessageEnvelope;
import com.webhook.platform.event.ingest.StoredEvent;

@Component
public class OutboxWriter {

    private final OutboxEventRepository repository;
    private final ObjectMapper objectMapper;

    public OutboxWriter(OutboxEventRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    public void appendDeliveryRequested(StoredEvent event, UUID endpointId, int replayGeneration, Instant now) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("eventId", event.getId().toString());
        payload.put("endpointId", endpointId.toString());
        payload.put("eventType", event.getEventType());
        payload.put("payload", event.getPayload());
        payload.put("replayGeneration", replayGeneration);
        append(
                event.getTenantId(),
                AmqpNames.TOPIC_EXCHANGE,
                AmqpNames.DELIVERY_REQUESTED,
                AmqpNames.DELIVERY_REQUESTED,
                payload,
                now);
    }

    public void appendReplayRequested(StoredEvent event, UUID endpointId, UUID replayId, Instant now) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("eventId", event.getId().toString());
        payload.put("endpointId", endpointId.toString());
        payload.put("replayId", replayId.toString());
        payload.put("eventType", event.getEventType());
        payload.put("payload", event.getPayload());
        append(
                event.getTenantId(),
                AmqpNames.TOPIC_EXCHANGE,
                AmqpNames.DELIVERY_REPLAY_REQUESTED,
                AmqpNames.DELIVERY_REPLAY_REQUESTED,
                payload,
                now);
    }

    public void appendRematch(UUID tenantId, UUID eventId, Instant now) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("eventId", eventId.toString());
        payload.put("tenantId", tenantId.toString());
        append(tenantId, "", AmqpNames.EVENT_REMATCH_DELAY_QUEUE, AmqpNames.EVENT_REMATCH, payload, now);
    }

    private void append(
            UUID tenantId,
            String exchange,
            String routingKey,
            String envelopeType,
            Map<String, Object> payload,
            Instant now) {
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
