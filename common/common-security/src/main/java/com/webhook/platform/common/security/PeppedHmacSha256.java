package com.webhook.platform.common.security;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Peppered HMAC-SHA256 used for API-key lookup. Gateway and Auth must produce the same digest.
 * This helper never holds a JWT private key.
 */
public final class PeppedHmacSha256 {

    private PeppedHmacSha256() {
    }

    public static String hex(String pepper, String value) {
        if (pepper == null || pepper.isBlank()) {
            throw new IllegalStateException("API_KEY_PEPPER must be set");
        }
        if (value == null) {
            throw new IllegalArgumentException("value must not be null");
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(pepper.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to compute HMAC-SHA256", ex);
        }
    }
}
