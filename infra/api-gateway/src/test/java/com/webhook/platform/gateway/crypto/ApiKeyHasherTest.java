package com.webhook.platform.gateway.crypto;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.webhook.platform.common.security.PeppedHmacSha256;
import com.webhook.platform.gateway.config.PlatformGatewayProperties;

class ApiKeyHasherTest {

    @Test
    void matchesSharedPepperedHmacAndAuthGoldenVector() {
        PlatformGatewayProperties properties = new PlatformGatewayProperties();
        properties.getApiKey().setPepper("unit-test-pepper");
        ApiKeyHasher hasher = new ApiKeyHasher(properties);

        String digest = hasher.hash("whk_live_abc");

        assertThat(digest)
                .isEqualTo(PeppedHmacSha256.hex("unit-test-pepper", "whk_live_abc"))
                .isEqualTo("b42c07148fd3ef6ba77c20a9e08929a577fea3c3c20305d43372865ab9d97670");
    }
}
