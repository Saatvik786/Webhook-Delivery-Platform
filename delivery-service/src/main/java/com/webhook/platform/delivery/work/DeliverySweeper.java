package com.webhook.platform.delivery.work;

import java.time.Instant;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.webhook.platform.delivery.config.DeliveryProperties;
import com.webhook.platform.delivery.http.AttemptBackoff;
import com.webhook.platform.delivery.http.ErrorCodes;
import com.webhook.platform.delivery.outbox.OutboxWriter;

@Component
public class DeliverySweeper {

    private static final Logger log = LoggerFactory.getLogger(DeliverySweeper.class);

    private final DeliveryAttemptRepository attemptRepository;
    private final DeliveryRepository deliveryRepository;
    private final OutboxWriter outboxWriter;
    private final DeliveryProperties properties;
    private final DeliveryWorkService deliveryWorkService;

    public DeliverySweeper(
            DeliveryAttemptRepository attemptRepository,
            DeliveryRepository deliveryRepository,
            OutboxWriter outboxWriter,
            DeliveryProperties properties,
            DeliveryWorkService deliveryWorkService) {
        this.attemptRepository = attemptRepository;
        this.deliveryRepository = deliveryRepository;
        this.outboxWriter = outboxWriter;
        this.properties = properties;
        this.deliveryWorkService = deliveryWorkService;
    }

    @Scheduled(fixedDelayString = "${delivery.sweeper.delay-ms:2000}")
    public void scheduledSweep() {
        if (!properties.getSweeper().isEnabled()) {
            return;
        }
        expireLeases();
        republishDueWakeups();
    }

    @Transactional
    public int expireLeases() {
        Instant now = Instant.now();
        int expired = 0;
        for (DeliveryAttempt attempt : attemptRepository.findExpiredStarted(now)) {
            int updated = attemptRepository.expireLease(attempt.getId(), ErrorCodes.LEASE_EXPIRED, now);
            if (updated == 0) {
                continue;
            }
            expired++;
            Delivery delivery = deliveryRepository.findByIdForUpdate(attempt.getDeliveryId()).orElse(null);
            if (delivery == null || delivery.isTerminal()) {
                continue;
            }
            if (attempt.getAttemptNo() >= delivery.getMaxAttempts()) {
                delivery.markExhausted(null, ErrorCodes.LEASE_EXPIRED, now);
                outboxWriter.appendExhausted(delivery, now);
            } else {
                int delayMs = AttemptBackoff.delayMs(properties.getRetry().getDelaysMs(), attempt.getAttemptNo());
                delivery.markRetrying(null, ErrorCodes.LEASE_EXPIRED, now.plusMillis(delayMs), now);
                outboxWriter.appendFailed(delivery, now);
                outboxWriter.appendWakeup(delivery, delayMs, now);
            }
            log.info(
                    "Sweeper expired lease attemptId={} deliveryId={} generation={} attemptNo={}",
                    attempt.getId(),
                    attempt.getDeliveryId(),
                    attempt.getReplayGeneration(),
                    attempt.getAttemptNo());
        }
        return expired;
    }

    public int republishDueWakeups() {
        Instant now = Instant.now();
        int n = 0;
        for (Delivery delivery : deliveryRepository.findDueWakeups(now, PageRequest.of(0, 50))) {
            deliveryWorkService.process(delivery.getId());
            n++;
        }
        return n;
    }

    public void expireAndRecover(UUID deliveryId) {
        expireLeases();
        deliveryWorkService.process(deliveryId);
    }
}
