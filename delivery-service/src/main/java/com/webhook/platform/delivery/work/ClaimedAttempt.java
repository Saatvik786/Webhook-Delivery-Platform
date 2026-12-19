package com.webhook.platform.delivery.work;

import java.util.Arrays;
import java.util.Map;
import java.util.UUID;

import com.webhook.platform.delivery.crypto.EncryptedSecret;
import com.webhook.platform.delivery.projection.EndpointProjection;

public record ClaimedAttempt(
        UUID attemptId,
        UUID deliveryId,
        UUID tenantId,
        UUID eventId,
        UUID endpointId,
        int replayGeneration,
        int attemptNo,
        UUID workerId,
        UUID leaseToken,
        String url,
        EncryptedSecret secret,
        Map<String, Object> payload,
        int timeoutMs) {

    static ClaimedAttempt of(
            Delivery delivery, DeliveryAttempt attempt, EndpointProjection endpoint, int timeoutMs) {
        EncryptedSecret stored = endpoint.encryptedSecret();
        EncryptedSecret copy = new EncryptedSecret(
                Arrays.copyOf(stored.ciphertext(), stored.ciphertext().length),
                Arrays.copyOf(stored.iv(), stored.iv().length),
                Arrays.copyOf(stored.tag(), stored.tag().length));
        return new ClaimedAttempt(
                attempt.getId(),
                delivery.getId(),
                delivery.getTenantId(),
                delivery.getEventId(),
                delivery.getEndpointId(),
                delivery.getReplayGeneration(),
                attempt.getAttemptNo(),
                attempt.getWorkerId(),
                attempt.getLeaseToken(),
                endpoint.getUrl(),
                copy,
                delivery.getPayload(),
                timeoutMs);
    }
}
