package com.webhook.platform.analytics.config;

import java.security.interfaces.RSAPublicKey;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import com.webhook.platform.common.security.RsaPublicKeyParser;

@Configuration
@EnableConfigurationProperties(AnalyticsProperties.class)
public class AnalyticsConfiguration {

    @Bean
    RSAPublicKey analyticsPublicKey(AnalyticsProperties properties) {
        return RsaPublicKeyParser.load(properties.getJwt().getPublicKey(), properties.getJwt().getPublicKeyPath());
    }

    @Bean
    JwtDecoder jwtDecoder(RSAPublicKey analyticsPublicKey, AnalyticsProperties properties) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(analyticsPublicKey).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(properties.getJwt().getIssuer()));
        return decoder;
    }
}
