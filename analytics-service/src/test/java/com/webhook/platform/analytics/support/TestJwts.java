package com.webhook.platform.analytics.support;

import java.security.KeyPair;
import java.security.interfaces.RSAPrivateKey;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.webhook.platform.common.security.JwtClaimNames;

public final class TestJwts {

    private TestJwts() {
    }

    public static String userToken(KeyPair pair, UUID tenantId) {
        try {
            Instant now = Instant.now();
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .issuer("webhook-platform-auth")
                    .subject(UUID.randomUUID().toString())
                    .issueTime(Date.from(now.minusSeconds(1)))
                    .expirationTime(Date.from(now.plusSeconds(300)))
                    .jwtID(UUID.randomUUID().toString())
                    .claim(JwtClaimNames.TENANT_ID, tenantId.toString())
                    .claim(JwtClaimNames.ROLE, "ADMIN")
                    .claim(JwtClaimNames.TOKEN_TYPE, JwtClaimNames.TOKEN_TYPE_USER)
                    .build();
            SignedJWT jwt = new SignedJWT(
                    new JWSHeader.Builder(JWSAlgorithm.RS256).type(JOSEObjectType.JWT).build(), claims);
            jwt.sign(new RSASSASigner((RSAPrivateKey) pair.getPrivate()));
            return jwt.serialize();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}
