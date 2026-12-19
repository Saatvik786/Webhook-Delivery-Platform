package com.webhook.platform.auth.support;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.Base64;

public final class PemTestKeys {

    private PemTestKeys() {
    }

    public static KeyPair generate() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    public static String privatePem(KeyPair pair) {
        return wrap("PRIVATE KEY", pair.getPrivate().getEncoded());
    }

    public static String publicPem(KeyPair pair) {
        return wrap("PUBLIC KEY", pair.getPublic().getEncoded());
    }

    private static String wrap(String type, byte[] encoded) {
        String body = Base64.getMimeEncoder(64, new byte[] {'\n'}).encodeToString(encoded);
        return "-----BEGIN " + type + "-----\n" + body + "\n-----END " + type + "-----\n";
    }
}
