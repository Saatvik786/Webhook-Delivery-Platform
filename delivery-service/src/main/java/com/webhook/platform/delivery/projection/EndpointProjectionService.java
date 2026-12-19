package com.webhook.platform.delivery.projection;

import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.webhook.platform.common.amqp.AmqpNames;
import com.webhook.platform.common.amqp.MessageEnvelope;
import com.webhook.platform.delivery.amqp.PayloadMaps;
import com.webhook.platform.delivery.work.ProcessedMessage;
import com.webhook.platform.delivery.work.ProcessedMessageRepository;

@Service
public class EndpointProjectionService {

    private static final Logger log = LoggerFactory.getLogger(EndpointProjectionService.class);

    private final EndpointProjectionRepository endpointProjectionRepository;
    private final ProcessedMessageRepository processedMessageRepository;

    public EndpointProjectionService(
            EndpointProjectionRepository endpointProjectionRepository,
            ProcessedMessageRepository processedMessageRepository) {
        this.endpointProjectionRepository = endpointProjectionRepository;
        this.processedMessageRepository = processedMessageRepository;
    }

    @Transactional
    public void applyConfig(MessageEnvelope envelope) {
        if (processedMessageRepository.existsById(envelope.messageId())) {
            return;
        }
        Map<String, Object> payload = envelope.payload();
        UUID endpointId = PayloadMaps.requireUuid(payload, "endpointId");
        long version = PayloadMaps.requireLong(payload, "configVersion");
        String status = AmqpNames.ENDPOINT_DELETED.equals(envelope.type())
                ? "DELETED"
                : PayloadMaps.requireString(payload, "status");
        String url = payload.get("url") == null ? null : String.valueOf(payload.get("url"));
        int timeoutMs = PayloadMaps.optionalInt(payload, "timeoutMs", 10_000);
        int maxRetries = PayloadMaps.optionalInt(payload, "maxRetries", 5);
        EndpointProjection row = loadOrCreate(envelope.tenantId(), endpointId);
        if (!VersionGate.shouldApply(version, row.getConfigVersion())) {
            log.info(
                    "Ignoring stale endpoint config endpointId={} tenantId={} incomingVersion={}",
                    endpointId,
                    envelope.tenantId(),
                    version);
            processedMessageRepository.save(new ProcessedMessage(envelope.messageId(), Instant.now()));
            return;
        }
        row.applyConfig(url, status, timeoutMs, maxRetries, version, Instant.now());
        endpointProjectionRepository.save(row);
        processedMessageRepository.save(new ProcessedMessage(envelope.messageId(), Instant.now()));
        log.info(
                "Applied endpoint config endpointId={} tenantId={} status={} configVersion={}",
                endpointId,
                envelope.tenantId(),
                status,
                version);
    }

    @Transactional
    public void applySecret(MessageEnvelope envelope) {
        if (processedMessageRepository.existsById(envelope.messageId())) {
            return;
        }
        Map<String, Object> payload = envelope.payload();
        UUID endpointId = PayloadMaps.requireUuid(payload, "endpointId");
        long version = PayloadMaps.requireLong(payload, "secretVersion");
        EndpointProjection row = loadOrCreate(envelope.tenantId(), endpointId);
        if (!VersionGate.shouldApply(version, row.getSecretVersion())) {
            log.info(
                    "Ignoring stale endpoint secret endpointId={} tenantId={} incomingVersion={}",
                    endpointId,
                    envelope.tenantId(),
                    version);
            processedMessageRepository.save(new ProcessedMessage(envelope.messageId(), Instant.now()));
            return;
        }
        byte[] ciphertext = Base64.getDecoder().decode(PayloadMaps.requireString(payload, "secretCiphertext"));
        byte[] iv = Base64.getDecoder().decode(PayloadMaps.requireString(payload, "secretIv"));
        byte[] tag = Base64.getDecoder().decode(PayloadMaps.requireString(payload, "secretTag"));
        row.applySecret(ciphertext, iv, tag, version, Instant.now());
        endpointProjectionRepository.save(row);
        processedMessageRepository.save(new ProcessedMessage(envelope.messageId(), Instant.now()));
        log.info(
                "Applied endpoint secret endpointId={} tenantId={} secretVersion={}",
                endpointId,
                envelope.tenantId(),
                version);
    }

    private EndpointProjection loadOrCreate(UUID tenantId, UUID endpointId) {
        return endpointProjectionRepository
                .findByTenantIdAndEndpointId(tenantId, endpointId)
                .orElseGet(() -> {
                    endpointProjectionRepository.insertIgnore(tenantId, endpointId);
                    return endpointProjectionRepository
                            .findByTenantIdAndEndpointId(tenantId, endpointId)
                            .orElseThrow();
                });
    }
}
