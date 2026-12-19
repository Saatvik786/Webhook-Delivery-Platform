package com.webhook.platform.auth.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.security.KeyPair;
import java.time.Duration;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jwt.SignedJWT;
import com.webhook.platform.auth.config.AuthProperties;
import com.webhook.platform.auth.support.PemTestKeys;
import com.webhook.platform.common.security.JwtClaimNames;

class JwtSignerTest {

    @Test
    void signsRs256UserTokensWithTenantClaim() throws Exception {
        KeyPair pair = PemTestKeys.generate();
        AuthProperties properties = new AuthProperties();
        properties.getJwt().setPrivateKey(PemTestKeys.privatePem(pair));
        properties.getJwt().setPublicKey(PemTestKeys.publicPem(pair));
        properties.getJwt().setIssuer("webhook-platform-auth");

        RsaKeyLoader loader = new RsaKeyLoader(properties);
        JwtSigner signer = new JwtSigner(properties, loader);
        UUID userId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();

        String token = signer.signUserToken(userId, tenantId, "ADMIN", Duration.ofMinutes(15));
        SignedJWT jwt = SignedJWT.parse(token);

        assertThat(jwt.getHeader().getAlgorithm().getName()).isEqualTo("RS256");
        assertThat(jwt.verify(new RSASSAVerifier(loader.publicKey()))).isTrue();
        assertThat(jwt.getJWTClaimsSet().getSubject()).isEqualTo(userId.toString());
        assertThat(jwt.getJWTClaimsSet().getStringClaim(JwtClaimNames.TENANT_ID)).isEqualTo(tenantId.toString());
        assertThat(jwt.getJWTClaimsSet().getStringClaim(JwtClaimNames.TOKEN_TYPE))
                .isEqualTo(JwtClaimNames.TOKEN_TYPE_USER);
    }
}
