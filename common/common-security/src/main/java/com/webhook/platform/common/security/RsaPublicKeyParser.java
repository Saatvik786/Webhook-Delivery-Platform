package com.webhook.platform.common.security;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * Loads an RSA public key from inline PEM or a file path. Never accepts a private key.
 */
public final class RsaPublicKeyParser {

    private RsaPublicKeyParser() {
    }

    public static RSAPublicKey load(String inlinePem, String path) {
        return parse(readPem(inlinePem, path));
    }

    public static RSAPublicKey parse(String pem) {
        try {
            byte[] decoded = decodePem(pem, "PUBLIC KEY");
            return (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(decoded));
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("Invalid RSA public key", ex);
        }
    }

    private static String readPem(String inline, String path) {
        if (inline != null && !inline.isBlank()) {
            return inline.replace("\\n", "\n");
        }
        if (path != null && !path.isBlank()) {
            try {
                return Files.readString(Path.of(path), StandardCharsets.UTF_8);
            } catch (Exception ex) {
                throw new IllegalStateException("Unable to read AUTH_JWT_PUBLIC_KEY from " + path, ex);
            }
        }
        throw new IllegalStateException("AUTH_JWT_PUBLIC_KEY or AUTH_JWT_PUBLIC_KEY_PATH must be set");
    }

    private static byte[] decodePem(String pem, String type) {
        String normalized = pem.replace("\r", "").trim();
        String header = "-----BEGIN " + type + "-----";
        String footer = "-----END " + type + "-----";
        if (!normalized.contains(header) || !normalized.contains(footer)) {
            throw new IllegalStateException("PEM must be an X.509 PUBLIC KEY (private keys are not accepted)");
        }
        String body = normalized.replace(header, "").replace(footer, "").replaceAll("\\s", "");
        return Base64.getDecoder().decode(body);
    }
}
