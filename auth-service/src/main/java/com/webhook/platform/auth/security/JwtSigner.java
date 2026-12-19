package com.webhook.platform.auth.security;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.webhook.platform.auth.config.AuthProperties;
import com.webhook.platform.common.security.JwtClaimNames;

@Component
public class JwtSigner {

    private final AuthProperties properties;
    private final RsaKeyLoader keys;

    public JwtSigner(AuthProperties properties, RsaKeyLoader keys) {
        this.properties = properties;
        this.keys = keys;
    }

    public String signUserToken(UUID userId, UUID tenantId, String role, Duration ttl) {
        return sign(userId.toString(), tenantId, role, JwtClaimNames.TOKEN_TYPE_USER, null, ttl);
    }

    public String signApiKeyToken(UUID apiKeyId, UUID tenantId, String scopes, Duration ttl) {
        return sign(apiKeyId.toString(), tenantId, "API", JwtClaimNames.TOKEN_TYPE_API_KEY, scopes, ttl);
    }

    private String sign(String subject, UUID tenantId, String role, String tokenType, String scopes, Duration ttl) {
        try {
            Instant now = Instant.now();
            JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder()
                    .issuer(properties.getJwt().getIssuer())
                    .subject(subject)
                    .issueTime(Date.from(now))
                    .expirationTime(Date.from(now.plus(ttl)))
                    .jwtID(UUID.randomUUID().toString())
                    .claim(JwtClaimNames.TENANT_ID, tenantId.toString())
                    .claim(JwtClaimNames.ROLE, role)
                    .claim(JwtClaimNames.TOKEN_TYPE, tokenType);
            if (scopes != null && !scopes.isBlank()) {
                claims.claim(JwtClaimNames.SCOPES, scopes);
            }
            SignedJWT jwt = new SignedJWT(
                    new JWSHeader.Builder(JWSAlgorithm.RS256).type(JOSEObjectType.JWT).build(), claims.build());
            jwt.sign(new RSASSASigner(keys.privateKey()));
            return jwt.serialize();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to sign JWT", ex);
        }
    }
}
