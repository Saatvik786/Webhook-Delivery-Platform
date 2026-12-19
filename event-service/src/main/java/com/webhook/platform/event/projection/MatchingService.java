package com.webhook.platform.event.projection;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.webhook.platform.event.ingest.StoredEvent;
import com.webhook.platform.event.outbox.OutboxWriter;

@Service
public class MatchingService {

    private static final Logger log = LoggerFactory.getLogger(MatchingService.class);
    private static final int GENERATION_ZERO = 0;

    private final SubscriptionProjectionRepository subscriptionProjectionRepository;
    private final DeliveryRequestRepository deliveryRequestRepository;
    private final DeliveryStatusProjectionRepository deliveryStatusProjectionRepository;
    private final OutboxWriter outboxWriter;

    public MatchingService(
            SubscriptionProjectionRepository subscriptionProjectionRepository,
            DeliveryRequestRepository deliveryRequestRepository,
            DeliveryStatusProjectionRepository deliveryStatusProjectionRepository,
            OutboxWriter outboxWriter) {
        this.subscriptionProjectionRepository = subscriptionProjectionRepository;
        this.deliveryRequestRepository = deliveryRequestRepository;
        this.deliveryStatusProjectionRepository = deliveryStatusProjectionRepository;
        this.outboxWriter = outboxWriter;
    }

    public List<UUID> findMatches(UUID tenantId, String eventType) {
        return subscriptionProjectionRepository.findMatchingEndpointIds(tenantId, eventType);
    }

    @Transactional
    public boolean requestGenerationZero(StoredEvent event, UUID endpointId, Instant now) {
        DeliveryRequestId requestId = new DeliveryRequestId(event.getId(), endpointId, GENERATION_ZERO);
        if (deliveryRequestRepository.existsById(requestId)) {
            return false;
        }
        try {
            deliveryRequestRepository.saveAndFlush(
                    new DeliveryRequest(event.getId(), endpointId, GENERATION_ZERO, event.getTenantId(), now));
        } catch (DataIntegrityViolationException ex) {
            return false;
        }
        seedPending(event, endpointId, now);
        outboxWriter.appendDeliveryRequested(event, endpointId, GENERATION_ZERO, now);
        log.info(
                "Queued delivery.requested eventId={} endpointId={} tenantId={} generation=0",
                event.getId(),
                endpointId,
                event.getTenantId());
        return true;
    }

    private void seedPending(StoredEvent event, UUID endpointId, Instant now) {
        DeliveryStatusProjectionId statusId =
                new DeliveryStatusProjectionId(event.getTenantId(), event.getId(), endpointId);
        if (deliveryStatusProjectionRepository.existsById(statusId)) {
            return;
        }
        deliveryStatusProjectionRepository.save(new DeliveryStatusProjection(
                event.getTenantId(),
                event.getId(),
                endpointId,
                GENERATION_ZERO,
                DeliveryStatusProjection.PENDING,
                0,
                null,
                null,
                now));
    }
}
