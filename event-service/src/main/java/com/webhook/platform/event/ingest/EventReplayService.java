package com.webhook.platform.event.ingest;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.webhook.platform.common.security.TenantContextHolder;
import com.webhook.platform.event.api.dto.ReplayEventRequest;
import com.webhook.platform.event.api.dto.ReplayResponse;
import com.webhook.platform.event.exception.EventExceptions;
import com.webhook.platform.event.outbox.OutboxWriter;
import com.webhook.platform.event.projection.DeliveryRequestRepository;
import com.webhook.platform.event.projection.EndpointStatusProjectionId;
import com.webhook.platform.event.projection.EndpointStatusProjectionRepository;
import com.webhook.platform.event.projection.MatchingService;
import com.webhook.platform.event.projection.ReplayCommand;
import com.webhook.platform.event.projection.ReplayCommandRepository;

@Service
public class EventReplayService {

    private static final Logger log = LoggerFactory.getLogger(EventReplayService.class);

    private final StoredEventRepository storedEventRepository;
    private final ReplayCommandRepository replayCommandRepository;
    private final DeliveryRequestRepository deliveryRequestRepository;
    private final EndpointStatusProjectionRepository endpointStatusProjectionRepository;
    private final MatchingService matchingService;
    private final OutboxWriter outboxWriter;

    public EventReplayService(
            StoredEventRepository storedEventRepository,
            ReplayCommandRepository replayCommandRepository,
            DeliveryRequestRepository deliveryRequestRepository,
            EndpointStatusProjectionRepository endpointStatusProjectionRepository,
            MatchingService matchingService,
            OutboxWriter outboxWriter) {
        this.storedEventRepository = storedEventRepository;
        this.replayCommandRepository = replayCommandRepository;
        this.deliveryRequestRepository = deliveryRequestRepository;
        this.endpointStatusProjectionRepository = endpointStatusProjectionRepository;
        this.matchingService = matchingService;
        this.outboxWriter = outboxWriter;
    }

    @Transactional
    public ReplayResponse replay(UUID eventId, String idempotencyKey, ReplayEventRequest request) {
        UUID tenantId = TenantContextHolder.require().tenantId();
        String key = EventPublishService.requireIdempotencyKey(idempotencyKey);
        var existing = replayCommandRepository.findByTenantIdAndIdempotencyKey(tenantId, key);
        if (existing.isPresent()) {
            return ReplayResponse.from(existing.get());
        }
        StoredEvent event = storedEventRepository
                .findByIdAndTenantId(eventId, tenantId)
                .orElseThrow(() -> EventExceptions.notFound("Event not found"));
        UUID requestedEndpoint = request == null ? null : request.endpointId();
        List<UUID> targets = resolveTargets(event, requestedEndpoint);
        Instant now = Instant.now();
        ReplayCommand command = new ReplayCommand(UUID.randomUUID(), tenantId, eventId, requestedEndpoint, key, now);
        try {
            replayCommandRepository.saveAndFlush(command);
        } catch (DataIntegrityViolationException ex) {
            return ReplayResponse.from(replayCommandRepository
                    .findByTenantIdAndIdempotencyKey(tenantId, key)
                    .orElseThrow(() -> ex));
        }
        for (UUID endpointId : targets) {
            outboxWriter.appendReplayRequested(event, endpointId, command.getId(), now);
        }
        log.info(
                "Queued delivery.replay.requested replayId={} eventId={} tenantId={} endpointCount={}",
                command.getId(),
                eventId,
                tenantId,
                targets.size());
        return ReplayResponse.from(command);
    }

    private List<UUID> resolveTargets(StoredEvent event, UUID endpointId) {
        if (endpointId != null) {
            if (!belongsToTenant(event, endpointId)) {
                throw EventExceptions.notFound("Event not found");
            }
            return List.of(endpointId);
        }
        List<UUID> previous = deliveryRequestRepository.findEndpointIdsByEventIdAndTenantId(
                event.getId(), event.getTenantId());
        if (!previous.isEmpty()) {
            return previous;
        }
        return matchingService.findMatches(event.getTenantId(), event.getEventType());
    }

    private boolean belongsToTenant(StoredEvent event, UUID endpointId) {
        return endpointStatusProjectionRepository.existsById(
                        new EndpointStatusProjectionId(event.getTenantId(), endpointId))
                || deliveryRequestRepository.existsByEventIdAndTenantIdAndEndpointId(
                        event.getId(), event.getTenantId(), endpointId);
    }
}
