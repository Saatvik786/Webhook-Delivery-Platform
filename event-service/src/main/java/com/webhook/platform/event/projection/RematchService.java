package com.webhook.platform.event.projection;

import java.time.Instant;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.webhook.platform.common.amqp.MessageEnvelope;
import com.webhook.platform.event.amqp.PayloadMaps;
import com.webhook.platform.event.ingest.StoredEvent;
import com.webhook.platform.event.ingest.StoredEventRepository;

@Service
public class RematchService {

    private static final Logger log = LoggerFactory.getLogger(RematchService.class);

    private final StoredEventRepository storedEventRepository;
    private final MatchingService matchingService;
    private final ProcessedMessageRepository processedMessageRepository;

    public RematchService(
            StoredEventRepository storedEventRepository,
            MatchingService matchingService,
            ProcessedMessageRepository processedMessageRepository) {
        this.storedEventRepository = storedEventRepository;
        this.matchingService = matchingService;
        this.processedMessageRepository = processedMessageRepository;
    }

    @Transactional
    public void rematch(MessageEnvelope envelope) {
        if (processedMessageRepository.existsById(envelope.messageId())) {
            return;
        }
        UUID eventId = PayloadMaps.requireUuid(envelope.payload(), "eventId");
        StoredEvent event = storedEventRepository
                .findByIdAndTenantId(eventId, envelope.tenantId())
                .orElse(null);
        if (event == null) {
            log.warn("Rematch skipped; event not found eventId={} tenantId={}", eventId, envelope.tenantId());
            processedMessageRepository.save(new ProcessedMessage(envelope.messageId(), Instant.now()));
            return;
        }
        Instant now = Instant.now();
        int queued = 0;
        for (UUID endpointId : matchingService.findMatches(event.getTenantId(), event.getEventType())) {
            if (matchingService.requestGenerationZero(event, endpointId, now)) {
                queued++;
            }
        }
        processedMessageRepository.save(new ProcessedMessage(envelope.messageId(), Instant.now()));
        log.info("Rematch complete eventId={} tenantId={} newlyQueued={}", eventId, envelope.tenantId(), queued);
    }
}
