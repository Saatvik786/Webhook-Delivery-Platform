package com.webhook.platform.auth.security;

import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;

@RestController
@RequestMapping("/api/v1")
public class JwksController {

    private final RsaKeyLoader keys;

    public JwksController(RsaKeyLoader keys) {
        this.keys = keys;
    }

    @GetMapping("/jwks")
    public Map<String, Object> jwks() {
        RSAKey jwk = new RSAKey.Builder(keys.publicKey()).keyID("auth-rs256").build();
        return new JWKSet(List.of(jwk)).toJSONObject(true);
    }
}
