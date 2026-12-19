package com.webhook.platform.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.util.Base64;

import org.junit.jupiter.api.Test;

class RsaPublicKeyParserTest {

    @Test
    void loadsX509PublicPem() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair pair = generator.generateKeyPair();
        String pem = wrap("PUBLIC KEY", pair.getPublic().getEncoded());

        RSAPublicKey parsed = RsaPublicKeyParser.parse(pem);
        RSAPublicKey expected = (RSAPublicKey) pair.getPublic();
        assertThat(parsed.getModulus()).isEqualTo(expected.getModulus());
    }

    @Test
    void rejectsPrivatePem() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        String privatePem = wrap("PRIVATE KEY", generator.generateKeyPair().getPrivate().getEncoded());

        assertThatThrownBy(() -> RsaPublicKeyParser.parse(privatePem))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("PUBLIC KEY");
    }

    private static String wrap(String type, byte[] encoded) {
        String body = Base64.getMimeEncoder(64, new byte[] {'\n'}).encodeToString(encoded);
        return "-----BEGIN " + type + "-----\n" + body + "\n-----END " + type + "-----\n";
    }
}
