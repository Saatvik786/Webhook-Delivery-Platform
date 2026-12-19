package com.webhook.platform.delivery.crypto;

public record EncryptedSecret(byte[] ciphertext, byte[] iv, byte[] tag) {
}
