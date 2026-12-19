package com.webhook.platform.gateway.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.KeyPair;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;

import com.webhook.platform.common.security.JwtClaimNames;
import com.webhook.platform.gateway.support.PemTestKeys;
import com.webhook.platform.gateway.support.TestJwts;

class JwtValidatorTest {

    private final KeyPair pair = PemTestKeys.generate();
    private JwtValidator validator;

    @BeforeEach
    void setUp() {
        NimbusReactiveJwtDecoder decoder =
                NimbusReactiveJwtDecoder.withPublicKey((RSAPublicKey) pair.getPublic()).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer("webhook-platform-auth"));
        validator = new JwtValidator(decoder);
    }

    @Test
    void acceptsAuthIssuedRs256Token() {
        UUID tenantId = UUID.randomUUID();
        String token = TestJwts.userToken(pair, tenantId, Instant.now().plusSeconds(300));

        var jwt = validator.validate(token).block();

        assertThat(jwt).isNotNull();
        assertThat(jwt.getClaimAsString(JwtClaimNames.TENANT_ID)).isEqualTo(tenantId.toString());
    }

    @Test
    void rejectsExpiredToken() {
        String token = TestJwts.userToken(pair, UUID.randomUUID(), Instant.now().minusSeconds(30));
        assertThatThrownBy(() -> validator.validate(token).block())
                .isInstanceOf(GatewayClientException.class)
                .hasMessageContaining("Invalid or expired");
    }

    @Test
    void rejectsWrongSignature() {
        KeyPair other = PemTestKeys.generate();
        String token = TestJwts.userToken(other, UUID.randomUUID(), Instant.now().plusSeconds(300));
        assertThatThrownBy(() -> validator.validate(token).block()).isInstanceOf(GatewayClientException.class);
    }
}
