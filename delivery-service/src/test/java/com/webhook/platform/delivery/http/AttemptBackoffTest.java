package com.webhook.platform.delivery.http;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class AttemptBackoffTest {

    @Test
    void mapsAttemptToDelayAndQueue() {
        List<Integer> delays = List.of(5000, 30_000, 120_000, 600_000, 1_800_000);
        assertThat(AttemptBackoff.delayMs(delays, 1)).isEqualTo(5000);
        assertThat(AttemptBackoff.retryQueue(5000)).isEqualTo("delivery.q.retry.5s");
        assertThat(AttemptBackoff.delayMs(delays, 5)).isEqualTo(1_800_000);
        assertThat(AttemptBackoff.retryQueue(1_800_000)).isEqualTo("delivery.q.retry.30m");
    }
}
