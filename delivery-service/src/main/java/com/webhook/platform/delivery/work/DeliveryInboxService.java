package com.webhook.platform.delivery.work;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.webhook.platform.common.amqp.MessageEnvelope;
import com.webhook.platform.delivery.projection.EndpointProjectionRepository;

@Service
public class DeliveryInboxService {

    private static final Logger log = LoggerFactory.getLogger(DeliveryInboxService.class);

    private final DeliveryRepository deliveryRepository;
    private final ProcessedMessageRepository processedMessageRepository;
    private final ProcessedReplayRepository processedReplayRepository;
    private final EndpointProjectionRepository endpointProjectionRepository;

    public DeliveryInboxService(
            DeliveryRepository deliveryRepository,
            ProcessedMessageRepository processedMessageRepository,
            ProcessedReplayRepository processedReplayRepository,
            EndpointProjectionRepository endpointProjectionRepository) {
        this.deliveryRepository = deliveryRepository;
        this.processedMessageRepository = processedMessageRepository;
        this.processedReplayRepository = processedReplayRepository;
        this.endpointProjectionRepository = endpointProjectionRepository;
    }

    @Transactional
    public Delivery ensureDelivery(
            MessageEnvelope envelope, UUID eventId, UUID endpointId, String eventType, Map<String, Object> payload) {
        var existing =
                deliveryRepository.findByTenantIdAndEventIdAndEndpointId(envelope.tenantId(), eventId, endpointId);
        Delivery delivery = existing.orElseGet(() -> insertDelivery(envelope, eventId, endpointId, eventType, payload));
        markProcessed(envelope.messageId());
        return delivery;
    }

    @Transactional
    public UUID applyReplay(
            MessageEnvelope envelope,
            UUID replayId,
            UUID eventId,
            UUID endpointId,
            String eventType,
            Map<String, Object> payload) {
        if (processedMessageRepository.existsById(envelope.messageId())) {
            return null;
        }
        try {
            processedReplayRepository.saveAndFlush(new ProcessedReplay(replayId, Instant.now()));
        } catch (DataIntegrityViolationException ex) {
            markProcessed(envelope.messageId());
            log.info("Duplicate replayId ignored replayId={} tenantId={}", replayId, envelope.tenantId());
            return null;
        }
        var existing = deliveryRepository.findByTenantIdAndEventIdAndEndpointId(
                envelope.tenantId(), eventId, endpointId);
        boolean created = existing.isEmpty();
        Delivery delivery = existing.orElseGet(() -> insertDelivery(envelope, eventId, endpointId, eventType, payload));
        delivery = deliveryRepository
                .findByIdAndTenantIdForUpdate(delivery.getId(), envelope.tenantId())
                .orElse(delivery);
        markProcessed(envelope.messageId());
        if (!created && delivery.isInFlight()) {
            log.info(
                    "Replay no-op in-flight deliveryId={} tenantId={} status={}",
                    delivery.getId(),
                    delivery.getTenantId(),
                    delivery.getStatus());
            return null;
        }
        if (!created) {
            int maxAttempts = endpointProjectionRepository
                    .findByTenantIdAndEndpointId(delivery.getTenantId(), delivery.getEndpointId())
                    .map(ep -> Math.max(1, ep.getMaxRetries()))
                    .orElse(delivery.getMaxAttempts());
            delivery.startReplay(maxAttempts, Instant.now());
        }
        log.info(
                "Replay started deliveryId={} tenantId={} endpointId={} generation={}",
                delivery.getId(),
                delivery.getTenantId(),
                delivery.getEndpointId(),
                delivery.getReplayGeneration());
        return delivery.getId();
    }

    @Transactional
    public void markProcessed(UUID messageId) {
        if (!processedMessageRepository.existsById(messageId)) {
            processedMessageRepository.save(new ProcessedMessage(messageId, Instant.now()));
        }
    }

    private Delivery insertDelivery(
            MessageEnvelope envelope, UUID eventId, UUID endpointId, String eventType, Map<String, Object> payload) {
        int maxAttempts = endpointProjectionRepository
                .findByTenantIdAndEndpointId(envelope.tenantId(), endpointId)
                .map(ep -> Math.max(1, ep.getMaxRetries()))
                .orElse(1);
        try {
            return deliveryRepository.saveAndFlush(new Delivery(
                    UUID.randomUUID(),
                    envelope.tenantId(),
                    eventId,
                    endpointId,
                    eventType,
                    payload,
                    maxAttempts,
                    Instant.now()));
        } catch (DataIntegrityViolationException ex) {
            return deliveryRepository
                    .findByTenantIdAndEventIdAndEndpointId(envelope.tenantId(), eventId, endpointId)
                    .orElseThrow(() -> ex);
        }
    }
}
