package com.webhook.platform.event.ingest;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.webhook.platform.common.security.TenantContextHolder;
import com.webhook.platform.event.api.dto.DeliveryStatusView;
import com.webhook.platform.event.api.dto.EventDetailResponse;
import com.webhook.platform.event.api.dto.EventPublishResult;
import com.webhook.platform.event.api.dto.EventResponse;
import com.webhook.platform.event.api.dto.PageResponse;
import com.webhook.platform.event.api.dto.PublishEventRequest;
import com.webhook.platform.event.exception.EventExceptions;
import com.webhook.platform.event.outbox.OutboxWriter;
import com.webhook.platform.event.projection.DeliveryStatusProjectionRepository;
import com.webhook.platform.event.projection.MatchingService;

@Service
public class EventPublishService {

    private static final Logger log = LoggerFactory.getLogger(EventPublishService.class);

    private final StoredEventRepository storedEventRepository;
    private final MatchingService matchingService;
    private final OutboxWriter outboxWriter;
    private final DeliveryStatusProjectionRepository deliveryStatusProjectionRepository;

    public EventPublishService(
            StoredEventRepository storedEventRepository,
            MatchingService matchingService,
            OutboxWriter outboxWriter,
            DeliveryStatusProjectionRepository deliveryStatusProjectionRepository) {
        this.storedEventRepository = storedEventRepository;
        this.matchingService = matchingService;
        this.outboxWriter = outboxWriter;
        this.deliveryStatusProjectionRepository = deliveryStatusProjectionRepository;
    }

    @Transactional
    public EventPublishResult publish(String idempotencyKey, PublishEventRequest request) {
        UUID tenantId = TenantContextHolder.require().tenantId();
        String key = requireIdempotencyKey(idempotencyKey);
        var existing = storedEventRepository.findByTenantIdAndIdempotencyKey(tenantId, key);
        if (existing.isPresent()) {
            return new EventPublishResult(false, EventResponse.from(existing.get()));
        }
        Instant now = Instant.now();
        StoredEvent event = new StoredEvent(
                UUID.randomUUID(),
                tenantId,
                request.eventType(),
                request.payload(),
                request.source(),
                key,
                now);
        try {
            storedEventRepository.saveAndFlush(event);
        } catch (DataIntegrityViolationException ex) {
            StoredEvent raced = storedEventRepository
                    .findByTenantIdAndIdempotencyKey(tenantId, key)
                    .orElseThrow(() -> ex);
            return new EventPublishResult(false, EventResponse.from(raced));
        }
        int matched = 0;
        for (UUID endpointId : matchingService.findMatches(tenantId, event.getEventType())) {
            if (matchingService.requestGenerationZero(event, endpointId, now)) {
                matched++;
            }
        }
        outboxWriter.appendRematch(tenantId, event.getId(), now);
        log.info(
                "Published event eventId={} tenantId={} eventType={} matchedEndpoints={}",
                event.getId(),
                tenantId,
                event.getEventType(),
                matched);
        return new EventPublishResult(true, EventResponse.from(event));
    }

    @Transactional(readOnly = true)
    public PageResponse<EventResponse> list(int page, int size) {
        UUID tenantId = TenantContextHolder.require().tenantId();
        int safeSize = Math.min(Math.max(size, 1), 100);
        int safePage = Math.max(page, 0);
        Page<StoredEvent> result =
                storedEventRepository.findByTenantIdOrderByCreatedAtDesc(tenantId, PageRequest.of(safePage, safeSize));
        List<EventResponse> items = result.getContent().stream().map(EventResponse::from).toList();
        return new PageResponse<>(items, safePage, safeSize, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public EventDetailResponse get(UUID id) {
        UUID tenantId = TenantContextHolder.require().tenantId();
        StoredEvent event = storedEventRepository
                .findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> EventExceptions.notFound("Event not found"));
        List<DeliveryStatusView> deliveries = deliveryStatusProjectionRepository
                .findByTenantIdAndEventIdOrderByEndpointIdAsc(tenantId, id)
                .stream()
                .map(DeliveryStatusView::from)
                .toList();
        return EventDetailResponse.from(event, deliveries);
    }

    static String requireIdempotencyKey(String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw EventExceptions.badRequest("Idempotency-Key is required");
        }
        if (idempotencyKey.length() > 200) {
            throw EventExceptions.badRequest("Idempotency-Key is too long");
        }
        return idempotencyKey;
    }
}
