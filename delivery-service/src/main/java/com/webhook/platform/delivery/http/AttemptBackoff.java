package com.webhook.platform.delivery.http;

import java.util.List;

public final class AttemptBackoff {

    private AttemptBackoff() {
    }

    public static int delayMs(List<Integer> delaysMs, int failedAttemptNo) {
        if (delaysMs == null || delaysMs.isEmpty()) {
            return 5000;
        }
        int index = Math.max(0, failedAttemptNo - 1);
        if (index >= delaysMs.size()) {
            return delaysMs.getLast();
        }
        return delaysMs.get(index);
    }

    public static String retryQueue(int delayMs) {
        if (delayMs <= 5_000) {
            return "delivery.q.retry.5s";
        }
        if (delayMs <= 30_000) {
            return "delivery.q.retry.30s";
        }
        if (delayMs <= 120_000) {
            return "delivery.q.retry.2m";
        }
        if (delayMs <= 600_000) {
            return "delivery.q.retry.10m";
        }
        return "delivery.q.retry.30m";
    }
}
