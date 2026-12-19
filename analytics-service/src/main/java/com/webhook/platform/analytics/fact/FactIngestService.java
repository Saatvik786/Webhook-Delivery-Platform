package com.webhook.platform.analytics.fact;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.webhook.platform.analytics.amqp.PayloadMaps;
import com.webhook.platform.common.amqp.MessageEnvelope;

@Service
public class FactIngestService {

    private static final Logger log = LoggerFactory.getLogger(FactIngestService.class);

    private final DeliveryFactRepository deliveryFactRepository;
    private final DailyEndpointStatsRepository dailyEndpointStatsRepository;
    private final ProcessedMessageRepository processedMessageRepository;

    public FactIngestService(
            DeliveryFactRepository deliveryFactRepository,
            DailyEndpointStatsRepository dailyEndpointStatsRepository,
            ProcessedMessageRepository processedMessageRepository) {
        this.deliveryFactRepository = deliveryFactRepository;
        this.dailyEndpointStatsRepository = dailyEndpointStatsRepository;
        this.processedMessageRepository = processedMessageRepository;
    }

    @Transactional
    public void ingest(MessageEnvelope envelope) {
        if (processedMessageRepository.existsById(envelope.messageId())) {
            return;
        }
        String status = FactStatus.fromType(envelope.type());
        if (status == null) {
            processedMessageRepository.save(new ProcessedMessage(envelope.messageId(), Instant.now()));
            log.warn("Ignoring unexpected fact type={}", envelope.type());
            return;
        }
        UUID eventId = PayloadMaps.requireUuid(envelope.payload(), "eventId");
        UUID endpointId = PayloadMaps.requireUuid(envelope.payload(), "endpointId");
        int replayGeneration = PayloadMaps.optionalInt(envelope.payload(), "replayGeneration", 0);
        Integer httpStatus = PayloadMaps.optionalInteger(envelope.payload(), "lastHttpStatus");
        Integer latencyMs = PayloadMaps.optionalInteger(envelope.payload(), "lastLatencyMs");
        String errorCode = PayloadMaps.optionalString(envelope.payload(), "lastErrorCode");
        Instant occurredAt = envelope.occurredAt() == null ? Instant.now() : envelope.occurredAt();
        Instant now = Instant.now();
        try {
            deliveryFactRepository.saveAndFlush(new DeliveryFact(
                    UUID.randomUUID(),
                    envelope.tenantId(),
                    eventId,
                    endpointId,
                    replayGeneration,
                    status,
                    httpStatus,
                    latencyMs,
                    errorCode,
                    occurredAt,
                    envelope.messageId()));
            LocalDate day = occurredAt.atZone(ZoneOffset.UTC).toLocalDate();
            dailyEndpointStatsRepository.increment(
                    envelope.tenantId(),
                    endpointId,
                    day,
                    FactStatus.SUCCESS.equals(status) ? 1 : 0,
                    FactStatus.FAILED.equals(status) ? 1 : 0,
                    FactStatus.EXHAUSTED.equals(status) ? 1 : 0,
                    latencyMs == null ? 0 : latencyMs,
                    latencyMs == null ? 0 : 1,
                    now);
            processedMessageRepository.save(new ProcessedMessage(envelope.messageId(), now));
        } catch (DataIntegrityViolationException ex) {
            log.info("Duplicate fact ignored messageId={} tenantId={}", envelope.messageId(), envelope.tenantId());
            return;
        }
        log.info(
                "Stored delivery fact tenantId={} eventId={} endpointId={} generation={} status={} httpStatus={} errorCode={} latencyMs={}",
                envelope.tenantId(),
                eventId,
                endpointId,
                replayGeneration,
                status,
                httpStatus,
                errorCode,
                latencyMs);
    }
}
