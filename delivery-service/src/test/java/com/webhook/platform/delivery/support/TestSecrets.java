package com.webhook.platform.delivery.support;

import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import com.webhook.platform.delivery.crypto.EncryptedSecret;

public final class TestSecrets {

    private static final byte[] KEK = "0123456789abcdef0123456789abcdef".getBytes();

    private TestSecrets() {
    }

    public static EncryptedSecret encrypt(byte[] kek, byte[] plaintext) {
        try {
            byte[] iv = new byte[12];
            new SecureRandom().nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(kek, "AES"), new GCMParameterSpec(128, iv));
            byte[] cipherAndTag = cipher.doFinal(plaintext);
            byte[] ciphertext = Arrays.copyOf(cipherAndTag, cipherAndTag.length - 16);
            byte[] tag = Arrays.copyOfRange(cipherAndTag, cipherAndTag.length - 16, cipherAndTag.length);
            return new EncryptedSecret(ciphertext, iv, tag);
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    public static Map<String, Object> secretPayload(UUID tenantId, UUID endpointId, long secretVersion, String plaintext) {
        EncryptedSecret secret = encrypt(KEK, plaintext.getBytes());
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("endpointId", endpointId.toString());
        payload.put("tenantId", tenantId.toString());
        payload.put("secretCiphertext", Base64.getEncoder().encodeToString(secret.ciphertext()));
        payload.put("secretIv", Base64.getEncoder().encodeToString(secret.iv()));
        payload.put("secretTag", Base64.getEncoder().encodeToString(secret.tag()));
        payload.put("keyVersion", 1);
        payload.put("secretVersion", secretVersion);
        return payload;
    }
}
