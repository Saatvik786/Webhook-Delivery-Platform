package com.webhook.platform.notification.mail;

import java.util.UUID;

public final class ExhaustedEmailComposer {

    private ExhaustedEmailComposer() {
    }

    public static String subject() {
        return "Webhook delivery exhausted";
    }

    public static String body(
            UUID tenantId,
            UUID eventId,
            UUID endpointId,
            int replayGeneration,
            int attemptCount,
            Integer lastHttpStatus,
            String lastErrorCode) {
        return """
                A webhook delivery has exhausted its retry budget.

                tenantId: %s
                eventId: %s
                endpointId: %s
                replayGeneration: %s
                attemptCount: %s
                lastHttpStatus: %s
                lastErrorCode: %s

                Replay the event from the Event API if the destination is healthy.
                """
                .formatted(
                        tenantId,
                        eventId,
                        endpointId,
                        replayGeneration,
                        attemptCount,
                        lastHttpStatus == null ? "-" : lastHttpStatus,
                        lastErrorCode == null ? "-" : lastErrorCode);
    }
}
