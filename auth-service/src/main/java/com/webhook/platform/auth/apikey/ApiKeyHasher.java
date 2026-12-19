package com.webhook.platform.auth.apikey;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.stereotype.Component;

import com.webhook.platform.auth.config.AuthProperties;

@Component
public class ApiKeyHasher {

    private final byte[] pepper;

    public ApiKeyHasher(AuthProperties properties) {
        String pepperValue = properties.getApiKey().getPepper();
        if (pepperValue == null || pepperValue.isBlank()) {
            throw new IllegalStateException("API_KEY_PEPPER must be set");
        }
        this.pepper = pepperValue.getBytes(StandardCharsets.UTF_8);
    }

    public String hash(String rawKey) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(pepper, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(rawKey.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to hash API key", ex);
        }
    }
}
