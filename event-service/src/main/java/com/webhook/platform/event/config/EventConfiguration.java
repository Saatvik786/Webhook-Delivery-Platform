package com.webhook.platform.event.config;

import java.security.interfaces.RSAPublicKey;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import com.webhook.platform.common.security.RsaPublicKeyParser;

@Configuration
@EnableConfigurationProperties(EventProperties.class)
public class EventConfiguration {

    @Bean
    RSAPublicKey eventPublicKey(EventProperties properties) {
        return RsaPublicKeyParser.load(properties.getJwt().getPublicKey(), properties.getJwt().getPublicKeyPath());
    }

    @Bean
    JwtDecoder jwtDecoder(RSAPublicKey eventPublicKey, EventProperties properties) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(eventPublicKey).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(properties.getJwt().getIssuer()));
        return decoder;
    }
}
