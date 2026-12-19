package com.webhook.platform.webhook.crypto;

public record EncryptedSecret(byte[] ciphertext, byte[] iv, byte[] tag, int keyVersion) {
}
