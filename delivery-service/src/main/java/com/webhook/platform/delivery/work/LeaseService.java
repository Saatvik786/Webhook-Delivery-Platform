package com.webhook.platform.delivery.work;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.webhook.platform.delivery.config.DeliveryProperties;
import com.webhook.platform.delivery.http.AttemptBackoff;
import com.webhook.platform.delivery.http.ErrorCodes;
import com.webhook.platform.delivery.http.HttpPostResult;
import com.webhook.platform.delivery.outbox.OutboxWriter;
import com.webhook.platform.delivery.projection.EndpointProjection;
import com.webhook.platform.delivery.projection.EndpointProjectionRepository;

@Service
public class LeaseService {

    private static final Logger log = LoggerFactory.getLogger(LeaseService.class);

    private final DeliveryRepository deliveryRepository;
    private final DeliveryAttemptRepository attemptRepository;
    private final EndpointProjectionRepository endpointProjectionRepository;
    private final OutboxWriter outboxWriter;
    private final DeliveryProperties properties;
    private final UUID workerId;

    public LeaseService(
            DeliveryRepository deliveryRepository,
            DeliveryAttemptRepository attemptRepository,
            EndpointProjectionRepository endpointProjectionRepository,
            OutboxWriter outboxWriter,
            DeliveryProperties properties,
            UUID deliveryWorkerId) {
        this.deliveryRepository = deliveryRepository;
        this.attemptRepository = attemptRepository;
        this.endpointProjectionRepository = endpointProjectionRepository;
        this.outboxWriter = outboxWriter;
        this.properties = properties;
        this.workerId = deliveryWorkerId;
    }

    @Transactional
    public Optional<ClaimedAttempt> claim(UUID deliveryId) {
        Delivery delivery = deliveryRepository.findByIdForUpdate(deliveryId).orElse(null);
        if (delivery == null || delivery.isTerminal()) {
            return Optional.empty();
        }
        Instant now = Instant.now();
        EndpointProjection endpoint = endpointProjectionRepository
                .findByTenantIdAndEndpointId(delivery.getTenantId(), delivery.getEndpointId())
                .orElse(null);
        if (endpoint != null && endpoint.isInactive() && endpoint.getConfigVersion() > 0) {
            delivery.markExhaustedWithoutHttpAttempt(ErrorCodes.ENDPOINT_INACTIVE, now);
            outboxWriter.appendExhausted(delivery, now);
            log.info(
                    "Delivery exhausted endpoint inactive deliveryId={} tenantId={} endpointId={}",
                    delivery.getId(),
                    delivery.getTenantId(),
                    delivery.getEndpointId());
            return Optional.empty();
        }
        if (endpoint == null || !endpoint.isHttpReady()) {
            schedulePrepareRetry(delivery, now);
            return Optional.empty();
        }
        delivery.snapshotMaxAttempts(endpoint.getMaxRetries());
        int attemptNo = delivery.getAttemptCount() + 1;
        if (attemptNo > delivery.getMaxAttempts()) {
            delivery.markExhaustedWithoutHttpAttempt(
                    delivery.getLastErrorCode() == null ? ErrorCodes.HTTP_STATUS : delivery.getLastErrorCode(), now);
            outboxWriter.appendExhausted(delivery, now);
            return Optional.empty();
        }
        if (attemptRepository.existsByDeliveryIdAndReplayGenerationAndAttemptNo(
                delivery.getId(), delivery.getReplayGeneration(), attemptNo)) {
            log.info(
                    "Skipped claim; attempt already exists deliveryId={} generation={} attemptNo={}",
                    delivery.getId(),
                    delivery.getReplayGeneration(),
                    attemptNo);
            return Optional.empty();
        }
        int timeoutMs = cappedTimeout(endpoint.getTimeoutMs());
        UUID leaseToken = UUID.randomUUID();
        Instant leaseExpiresAt = now.plusMillis(timeoutMs + properties.getHttp().getLeaseBufferMs());
        DeliveryAttempt attempt = new DeliveryAttempt(
                UUID.randomUUID(),
                delivery.getId(),
                delivery.getTenantId(),
                delivery.getReplayGeneration(),
                attemptNo,
                workerId,
                leaseToken,
                leaseExpiresAt,
                now);
        try {
            attemptRepository.saveAndFlush(attempt);
        } catch (DataIntegrityViolationException ex) {
            log.info(
                    "Lost claim race deliveryId={} generation={} attemptNo={}",
                    delivery.getId(),
                    delivery.getReplayGeneration(),
                    attemptNo);
            return Optional.empty();
        }
        log.info(
                "Claimed attempt deliveryId={} tenantId={} endpointId={} generation={} attemptNo={} workerId={}",
                delivery.getId(),
                delivery.getTenantId(),
                delivery.getEndpointId(),
                delivery.getReplayGeneration(),
                attemptNo,
                workerId);
        return Optional.of(ClaimedAttempt.of(delivery, attempt, endpoint, timeoutMs));
    }

    @Transactional
    public boolean complete(ClaimedAttempt claim, HttpPostResult result) {
        AttemptStatus status = result.success() ? AttemptStatus.SUCCEEDED : AttemptStatus.FAILED;
        int updated = attemptRepository.casFinish(
                claim.attemptId(),
                claim.workerId(),
                claim.leaseToken(),
                status,
                result.httpStatus(),
                result.latencyMs(),
                result.errorCode(),
                result.sanitizedMessage(),
                Instant.now());
        if (updated == 0) {
            log.warn(
                    "Zombie completion ignored attemptId={} workerId={} deliveryId={}",
                    claim.attemptId(),
                    claim.workerId(),
                    claim.deliveryId());
            return false;
        }
        Delivery delivery = deliveryRepository.findByIdForUpdate(claim.deliveryId()).orElseThrow();
        Instant now = Instant.now();
        if (result.success()) {
            delivery.markSuccess(result.httpStatus(), now);
            outboxWriter.appendSucceeded(delivery, result.latencyMs(), now);
            log.info(
                    "Delivery succeeded deliveryId={} tenantId={} endpointId={} generation={} attemptNo={} httpStatus={} latencyMs={}",
                    delivery.getId(),
                    delivery.getTenantId(),
                    delivery.getEndpointId(),
                    delivery.getReplayGeneration(),
                    claim.attemptNo(),
                    result.httpStatus(),
                    result.latencyMs());
            return true;
        }
        boolean exhaust = nonRetryable(result) || claim.attemptNo() >= delivery.getMaxAttempts();
        if (exhaust) {
            delivery.markExhausted(result.httpStatus(), result.errorCode(), now);
            outboxWriter.appendExhausted(delivery, result.latencyMs(), now);
            log.info(
                    "Delivery exhausted deliveryId={} tenantId={} endpointId={} generation={} attemptNo={} errorCode={}",
                    delivery.getId(),
                    delivery.getTenantId(),
                    delivery.getEndpointId(),
                    delivery.getReplayGeneration(),
                    claim.attemptNo(),
                    result.errorCode());
            return true;
        }
        int delayMs = AttemptBackoff.delayMs(properties.getRetry().getDelaysMs(), claim.attemptNo());
        delivery.markRetrying(result.httpStatus(), result.errorCode(), now.plusMillis(delayMs), now);
        outboxWriter.appendFailed(delivery, result.latencyMs(), now);
        outboxWriter.appendWakeup(delivery, delayMs, now);
        log.info(
                "Delivery retrying deliveryId={} tenantId={} endpointId={} generation={} attemptNo={} errorCode={} delayMs={}",
                delivery.getId(),
                delivery.getTenantId(),
                delivery.getEndpointId(),
                delivery.getReplayGeneration(),
                claim.attemptNo(),
                result.errorCode(),
                delayMs);
        return true;
    }

    private void schedulePrepareRetry(Delivery delivery, Instant now) {
        if (delivery.getPrepareRetryCount() + 1 >= properties.getPrepare().getMaxRetries()) {
            delivery.markExhaustedWithoutHttpAttempt(ErrorCodes.PROJECTION_NOT_READY, now);
            outboxWriter.appendExhausted(delivery, now);
            log.info(
                    "Delivery exhausted projection not ready deliveryId={} tenantId={} endpointId={}",
                    delivery.getId(),
                    delivery.getTenantId(),
                    delivery.getEndpointId());
            return;
        }
        int delayMs = properties.getPrepare().getDelayMs();
        delivery.markPrepareRetry(now.plusMillis(delayMs), now);
        outboxWriter.appendWakeup(delivery, delayMs, now);
        log.info(
                "Prepare retry scheduled deliveryId={} tenantId={} endpointId={} prepareRetryCount={}",
                delivery.getId(),
                delivery.getTenantId(),
                delivery.getEndpointId(),
                delivery.getPrepareRetryCount());
    }

    private int cappedTimeout(int timeoutMs) {
        int cap = properties.getHttp().getPlatformTimeoutCapMs();
        return Math.min(Math.max(timeoutMs, 1), cap);
    }

    static boolean nonRetryable(HttpPostResult result) {
        Integer status = result.httpStatus();
        if (status == null) {
            return false;
        }
        return status == 400
                || status == 401
                || status == 403
                || status == 404
                || status == 405
                || status == 410
                || status == 422;
    }
}
