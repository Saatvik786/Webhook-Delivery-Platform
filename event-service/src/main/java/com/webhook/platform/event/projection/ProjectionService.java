package com.webhook.platform.event.projection;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.webhook.platform.common.amqp.AmqpNames;
import com.webhook.platform.common.amqp.MessageEnvelope;
import com.webhook.platform.event.amqp.PayloadMaps;

@Service
public class ProjectionService {

    private static final Logger log = LoggerFactory.getLogger(ProjectionService.class);

    private final EndpointStatusProjectionRepository endpointStatusProjectionRepository;
    private final SubscriptionProjectionRepository subscriptionProjectionRepository;
    private final DeliveryStatusProjectionRepository deliveryStatusProjectionRepository;
    private final ProcessedMessageRepository processedMessageRepository;

    public ProjectionService(
            EndpointStatusProjectionRepository endpointStatusProjectionRepository,
            SubscriptionProjectionRepository subscriptionProjectionRepository,
            DeliveryStatusProjectionRepository deliveryStatusProjectionRepository,
            ProcessedMessageRepository processedMessageRepository) {
        this.endpointStatusProjectionRepository = endpointStatusProjectionRepository;
        this.subscriptionProjectionRepository = subscriptionProjectionRepository;
        this.deliveryStatusProjectionRepository = deliveryStatusProjectionRepository;
        this.processedMessageRepository = processedMessageRepository;
    }

    @Transactional
    public void applyConfigOrSubscription(MessageEnvelope envelope) {
        if (alreadyProcessed(envelope.messageId())) {
            return;
        }
        switch (envelope.type()) {
            case AmqpNames.ENDPOINT_UPSERTED -> applyEndpoint(envelope, false);
            case AmqpNames.ENDPOINT_DELETED -> applyEndpoint(envelope, true);
            case AmqpNames.SUBSCRIPTION_UPSERTED -> applySubscription(envelope, false);
            case AmqpNames.SUBSCRIPTION_DELETED -> applySubscription(envelope, true);
            default -> log.warn("Ignoring unexpected projection type={}", envelope.type());
        }
        markProcessed(envelope.messageId());
    }

    @Transactional
    public void applyDeliveryStatus(MessageEnvelope envelope) {
        if (alreadyProcessed(envelope.messageId())) {
            return;
        }
        String status = statusFromType(envelope.type());
        if (status == null) {
            log.warn("Ignoring unexpected delivery-status type={}", envelope.type());
            markProcessed(envelope.messageId());
            return;
        }
        Map<String, Object> payload = envelope.payload();
        UUID eventId = PayloadMaps.requireUuid(payload, "eventId");
        UUID endpointId = PayloadMaps.requireUuid(payload, "endpointId");
        int replayGeneration = PayloadMaps.optionalInt(payload, "replayGeneration") == null
                ? 0
                : PayloadMaps.optionalInt(payload, "replayGeneration");
        int attemptCount = PayloadMaps.optionalInt(payload, "attemptCount") == null
                ? 0
                : PayloadMaps.optionalInt(payload, "attemptCount");
        Integer lastHttpStatus = PayloadMaps.optionalInt(payload, "lastHttpStatus");
        String lastErrorCode = PayloadMaps.optionalString(payload, "lastErrorCode");
        Instant now = Instant.now();
        DeliveryStatusProjectionId id =
                new DeliveryStatusProjectionId(envelope.tenantId(), eventId, endpointId);
        DeliveryStatusProjection row = deliveryStatusProjectionRepository
                .findById(id)
                .orElseGet(() -> new DeliveryStatusProjection(
                        envelope.tenantId(),
                        eventId,
                        endpointId,
                        replayGeneration,
                        status,
                        attemptCount,
                        lastHttpStatus,
                        lastErrorCode,
                        now));
        row.apply(replayGeneration, status, attemptCount, lastHttpStatus, lastErrorCode, now);
        deliveryStatusProjectionRepository.save(row);
        markProcessed(envelope.messageId());
        log.info(
                "Applied delivery status type={} eventId={} endpointId={} tenantId={}",
                envelope.type(),
                eventId,
                endpointId,
                envelope.tenantId());
    }

    private void applyEndpoint(MessageEnvelope envelope, boolean deleted) {
        Map<String, Object> payload = envelope.payload();
        UUID endpointId = PayloadMaps.requireUuid(payload, "endpointId");
        long version = PayloadMaps.requireLong(payload, "configVersion");
        String status = deleted ? "DELETED" : PayloadMaps.requireString(payload, "status");
        EndpointStatusProjectionId id = new EndpointStatusProjectionId(envelope.tenantId(), endpointId);
        var existing = endpointStatusProjectionRepository.findById(id);
        if (existing.isPresent() && !VersionGate.shouldApply(version, existing.get().getConfigVersion())) {
            log.info(
                    "Ignoring stale endpoint projection endpointId={} tenantId={} incomingVersion={}",
                    endpointId,
                    envelope.tenantId(),
                    version);
            return;
        }
        if (existing.isPresent()) {
            existing.get().apply(status, version, Instant.now());
        } else {
            endpointStatusProjectionRepository.save(new EndpointStatusProjection(
                    envelope.tenantId(), endpointId, status, version, Instant.now()));
        }
        log.info(
                "Applied endpoint projection endpointId={} tenantId={} status={} configVersion={}",
                endpointId,
                envelope.tenantId(),
                status,
                version);
    }

    private void applySubscription(MessageEnvelope envelope, boolean deleted) {
        Map<String, Object> payload = envelope.payload();
        UUID endpointId = PayloadMaps.requireUuid(payload, "endpointId");
        String eventType = PayloadMaps.requireString(payload, "eventType");
        long version = PayloadMaps.requireLong(payload, "subscriptionVersion");
        SubscriptionProjectionId id = new SubscriptionProjectionId(envelope.tenantId(), endpointId, eventType);
        var existing = subscriptionProjectionRepository.findById(id);
        if (existing.isPresent() && !VersionGate.shouldApply(version, existing.get().getSubscriptionVersion())) {
            log.info(
                    "Ignoring stale subscription projection endpointId={} tenantId={} eventType={} incomingVersion={}",
                    endpointId,
                    envelope.tenantId(),
                    eventType,
                    version);
            return;
        }
        if (existing.isPresent()) {
            existing.get().apply(version, deleted, Instant.now());
        } else {
            subscriptionProjectionRepository.save(new SubscriptionProjection(
                    envelope.tenantId(), endpointId, eventType, version, deleted, Instant.now()));
        }
        log.info(
                "Applied subscription projection endpointId={} tenantId={} eventType={} deleted={} subscriptionVersion={}",
                endpointId,
                envelope.tenantId(),
                eventType,
                deleted,
                version);
    }

    private boolean alreadyProcessed(UUID messageId) {
        return processedMessageRepository.existsById(messageId);
    }

    private void markProcessed(UUID messageId) {
        processedMessageRepository.save(new ProcessedMessage(messageId, Instant.now()));
    }

    private static String statusFromType(String type) {
        return switch (type) {
            case AmqpNames.DELIVERY_SUCCEEDED -> DeliveryStatusProjection.SUCCESS;
            case AmqpNames.DELIVERY_FAILED -> DeliveryStatusProjection.RETRYING;
            case AmqpNames.DELIVERY_EXHAUSTED -> DeliveryStatusProjection.EXHAUSTED;
            default -> null;
        };
    }
}
