package com.webhook.platform.delivery.http;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

class HmacSignerTest {

    @Test
    void signsTimestampDotBody() {
        byte[] secret = "whsec_test".getBytes(StandardCharsets.UTF_8);
        String first = HmacSigner.sha256Hex(secret, "1700000000", "{\"a\":1}");
        String second = HmacSigner.sha256Hex(secret, "1700000000", "{\"a\":1}");
        String other = HmacSigner.sha256Hex(secret, "1700000001", "{\"a\":1}");
        assertThat(first).hasSize(64).isEqualTo(second).isNotEqualTo(other);
    }
}
