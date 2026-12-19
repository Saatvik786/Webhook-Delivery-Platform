package com.webhook.platform.event.projection;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class VersionGateTest {

    @Test
    void appliesWhenMissingOrStrictlyNewer() {
        assertThat(VersionGate.shouldApply(1, null)).isTrue();
        assertThat(VersionGate.shouldApply(2, 1L)).isTrue();
        assertThat(VersionGate.shouldApply(1, 1L)).isFalse();
        assertThat(VersionGate.shouldApply(1, 5L)).isFalse();
    }
}
