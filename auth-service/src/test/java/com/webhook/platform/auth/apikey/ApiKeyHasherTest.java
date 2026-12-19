package com.webhook.platform.auth.apikey;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import com.webhook.platform.auth.config.AuthProperties;

class ApiKeyHasherTest {

    @Test
    void hashesAreStableAndPeppered() {
        AuthProperties properties = new AuthProperties();
        properties.getApiKey().setPepper("unit-test-pepper");
        ApiKeyHasher hasher = new ApiKeyHasher(properties);

        String first = hasher.hash("whk_live_abc");
        String second = hasher.hash("whk_live_abc");
        String other = hasher.hash("whk_live_xyz");

        assertThat(first).isEqualTo(second).hasSize(64).isNotEqualTo(other);
    }

    @Test
    void rejectsMissingPepper() {
        assertThatThrownBy(() -> new ApiKeyHasher(new AuthProperties()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("API_KEY_PEPPER");
    }
}
