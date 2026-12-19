package com.webhook.platform.delivery.crypto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;

import com.webhook.platform.delivery.config.DeliveryProperties;
import com.webhook.platform.delivery.support.TestSecrets;

class AesGcmDecryptorTest {

    @Test
    void decryptsWebhookCompatibleBlobAndClearsCopy() throws Exception {
        byte[] kek = "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8);
        byte[] plain = "whsec_super-secret".getBytes(StandardCharsets.UTF_8);
        EncryptedSecret encrypted = TestSecrets.encrypt(kek, plain);

        DeliveryProperties properties = new DeliveryProperties();
        properties.getSecret().setKek("0123456789abcdef0123456789abcdef");
        AesGcmDecryptor decryptor = new AesGcmDecryptor(properties);

        byte[] decrypted = decryptor.decrypt(encrypted);
        assertThat(decrypted).isEqualTo(plain);
        byte[] cleared = AesGcmDecryptor.copyAndClear(decrypted);
        assertThat(cleared).isEqualTo(plain);
        assertThat(decrypted).containsOnly((byte) 0);
    }

    @Test
    void rejectsMissingKek() {
        DeliveryProperties properties = new DeliveryProperties();
        properties.getSecret().setKek(" ");
        assertThatThrownBy(() -> new AesGcmDecryptor(properties))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ENDPOINT_SECRET_KEK");
    }

    @Test
    void encryptHelperUsesGcmTag() throws Exception {
        byte[] kek = "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8);
        EncryptedSecret secret = TestSecrets.encrypt(kek, "x".getBytes(StandardCharsets.UTF_8));
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        byte[] cipherAndTag = Arrays.copyOf(secret.ciphertext(), secret.ciphertext().length + secret.tag().length);
        System.arraycopy(secret.tag(), 0, cipherAndTag, secret.ciphertext().length, secret.tag().length);
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(kek, "AES"), new GCMParameterSpec(128, secret.iv()));
        assertThat(new String(cipher.doFinal(cipherAndTag), StandardCharsets.UTF_8)).isEqualTo("x");
        assertThat(Base64.getEncoder().encodeToString(secret.ciphertext())).isNotBlank();
    }
}
