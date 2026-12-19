package com.webhook.platform.webhook.crypto;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.stereotype.Component;

import com.webhook.platform.webhook.config.WebhookProperties;

@Component
public class AesGcmEncryptor {

    private static final int GCM_TAG_BITS = 128;
    private static final int IV_LENGTH = 12;
    private static final int TAG_LENGTH = 16;

    private final byte[] kek;
    private final int keyVersion;
    private final SecureRandom random = new SecureRandom();

    public AesGcmEncryptor(WebhookProperties properties) {
        this.kek = decodeKek(properties.getSecret().getKek());
        this.keyVersion = properties.getSecret().getKeyVersion();
    }

    public EncryptedSecret encrypt(byte[] plaintext) {
        try {
            byte[] iv = new byte[IV_LENGTH];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(kek, "AES"), new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] cipherAndTag = cipher.doFinal(plaintext);
            byte[] ciphertext = Arrays.copyOf(cipherAndTag, cipherAndTag.length - TAG_LENGTH);
            byte[] tag = Arrays.copyOfRange(cipherAndTag, cipherAndTag.length - TAG_LENGTH, cipherAndTag.length);
            return new EncryptedSecret(ciphertext, iv, tag, keyVersion);
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to encrypt endpoint secret", ex);
        }
    }

    public byte[] decrypt(EncryptedSecret secret) {
        try {
            byte[] cipherAndTag = new byte[secret.ciphertext().length + secret.tag().length];
            System.arraycopy(secret.ciphertext(), 0, cipherAndTag, 0, secret.ciphertext().length);
            System.arraycopy(secret.tag(), 0, cipherAndTag, secret.ciphertext().length, secret.tag().length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(
                    Cipher.DECRYPT_MODE,
                    new SecretKeySpec(kek, "AES"),
                    new GCMParameterSpec(GCM_TAG_BITS, secret.iv()));
            return cipher.doFinal(cipherAndTag);
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to decrypt endpoint secret", ex);
        }
    }

    static byte[] decodeKek(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalStateException("ENDPOINT_SECRET_KEK must be set");
        }
        String trimmed = raw.trim();
        if (trimmed.length() == 64 && trimmed.chars().allMatch(c -> Character.digit(c, 16) >= 0)) {
            byte[] hex = hexToBytes(trimmed);
            if (hex.length == 32) {
                return hex;
            }
        }
        try {
            byte[] decoded = Base64.getDecoder().decode(trimmed);
            if (decoded.length == 32) {
                return decoded;
            }
        } catch (IllegalArgumentException ignored) {
            // fall through to raw UTF-8
        }
        byte[] utf8 = trimmed.getBytes(StandardCharsets.UTF_8);
        if (utf8.length == 32) {
            return utf8;
        }
        throw new IllegalStateException("ENDPOINT_SECRET_KEK must be 32 bytes (raw, hex, or base64)");
    }

    private static byte[] hexToBytes(String hex) {
        byte[] out = new byte[hex.length() / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        }
        return out;
    }
}
