package com.webhook.platform.gateway.auth;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.stereotype.Component;

import reactor.core.publisher.Mono;

@Component
public class JwtValidator {

    private final ReactiveJwtDecoder decoder;

    public JwtValidator(ReactiveJwtDecoder decoder) {
        this.decoder = decoder;
    }

    public Mono<Jwt> validate(String token) {
        return decoder.decode(token)
                .onErrorMap(ex -> GatewayClientException.unauthorized("Invalid or expired access token"));
    }
}
