package com.webhook.platform.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class PeppedHmacSha256Test {

    @Test
    void hashesAreStablePepperedAndMatchAuthAlgorithm() {
        String first = PeppedHmacSha256.hex("unit-test-pepper", "whk_live_abc");
        String second = PeppedHmacSha256.hex("unit-test-pepper", "whk_live_abc");
        String other = PeppedHmacSha256.hex("unit-test-pepper", "whk_live_xyz");

        assertThat(first)
                .isEqualTo(second)
                .isEqualTo("b42c07148fd3ef6ba77c20a9e08929a577fea3c3c20305d43372865ab9d97670")
                .hasSize(64)
                .isNotEqualTo(other);
    }

    @Test
    void rejectsMissingPepper() {
        assertThatThrownBy(() -> PeppedHmacSha256.hex(" ", "whk_live_abc"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("API_KEY_PEPPER");
    }
}
