package com.webhook.platform.auth.security;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

import org.springframework.stereotype.Component;

import com.webhook.platform.auth.config.AuthProperties;

@Component
public class RsaKeyLoader {

    private final RSAPrivateKey privateKey;
    private final RSAPublicKey publicKey;

    public RsaKeyLoader(AuthProperties properties) {
        AuthProperties.Jwt jwt = properties.getJwt();
        this.privateKey = parsePrivateKey(readPem(jwt.getPrivateKey(), jwt.getPrivateKeyPath(), "AUTH_JWT_PRIVATE_KEY"));
        this.publicKey = parsePublicKey(readPem(jwt.getPublicKey(), jwt.getPublicKeyPath(), "AUTH_JWT_PUBLIC_KEY"));
    }

    public RSAPrivateKey privateKey() {
        return privateKey;
    }

    public RSAPublicKey publicKey() {
        return publicKey;
    }

    private static String readPem(String inline, String path, String name) {
        if (inline != null && !inline.isBlank()) {
            return inline.replace("\\n", "\n");
        }
        if (path != null && !path.isBlank()) {
            try {
                return Files.readString(Path.of(path), StandardCharsets.UTF_8);
            } catch (Exception ex) {
                throw new IllegalStateException("Unable to read " + name + " from " + path, ex);
            }
        }
        throw new IllegalStateException(name + " or its PATH must be set. Auth is the only signer.");
    }

    private static RSAPrivateKey parsePrivateKey(String pem) {
        try {
            byte[] decoded = decodePem(pem, "PRIVATE KEY");
            return (RSAPrivateKey) KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(decoded));
        } catch (Exception ex) {
            throw new IllegalStateException("Invalid RSA private key (PKCS#8 PEM required)", ex);
        }
    }

    private static RSAPublicKey parsePublicKey(String pem) {
        try {
            byte[] decoded = decodePem(pem, "PUBLIC KEY");
            return (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(decoded));
        } catch (Exception ex) {
            throw new IllegalStateException("Invalid RSA public key", ex);
        }
    }

    private static byte[] decodePem(String pem, String type) {
        String normalized = pem.replace("\r", "").trim();
        String header = "-----BEGIN " + type + "-----";
        String footer = "-----END " + type + "-----";
        String body = normalized.replace(header, "").replace(footer, "").replaceAll("\\s", "");
        return Base64.getDecoder().decode(body);
    }
}
