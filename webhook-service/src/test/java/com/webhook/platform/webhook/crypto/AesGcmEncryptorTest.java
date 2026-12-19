package com.webhook.platform.webhook.crypto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import com.webhook.platform.webhook.config.WebhookProperties;

class AesGcmEncryptorTest {

    @Test
    void roundTripsAndDoesNotStorePlaintext() {
        AesGcmEncryptor encryptor = encryptor("0123456789abcdef0123456789abcdef");
        byte[] plain = "whsec_super-secret".getBytes(StandardCharsets.UTF_8);

        EncryptedSecret first = encryptor.encrypt(plain);
        EncryptedSecret second = encryptor.encrypt(plain);

        assertThat(first.ciphertext()).isNotEqualTo(plain);
        assertThat(first.iv()).hasSize(12);
        assertThat(first.tag()).hasSize(16);
        assertThat(first.ciphertext()).isNotEqualTo(second.ciphertext());
        assertThat(encryptor.decrypt(first)).isEqualTo(plain);
        assertThat(new String(first.ciphertext(), StandardCharsets.UTF_8)).doesNotContain("whsec_");
    }

    @Test
    void rejectsMissingKek() {
        assertThatThrownBy(() -> encryptor(" "))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ENDPOINT_SECRET_KEK");
    }

    private static AesGcmEncryptor encryptor(String kek) {
        WebhookProperties properties = new WebhookProperties();
        properties.getSecret().setKek(kek);
        return new AesGcmEncryptor(properties);
    }
}
