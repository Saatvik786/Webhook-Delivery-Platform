package com.webhook.platform.gateway.crypto;

import org.springframework.stereotype.Component;

import com.webhook.platform.common.security.PeppedHmacSha256;
import com.webhook.platform.gateway.config.PlatformGatewayProperties;

@Component
public class ApiKeyHasher {

    private final String pepper;

    public ApiKeyHasher(PlatformGatewayProperties properties) {
        this.pepper = properties.getApiKey().getPepper();
        if (this.pepper == null || this.pepper.isBlank()) {
            throw new IllegalStateException("API_KEY_PEPPER must be set");
        }
    }

    public String hash(String rawKey) {
        return PeppedHmacSha256.hex(pepper, rawKey);
    }
}
