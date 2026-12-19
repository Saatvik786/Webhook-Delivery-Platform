package com.webhook.platform.gateway.config;

import java.security.interfaces.RSAPublicKey;
import java.time.Duration;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cloud.circuitbreaker.resilience4j.ReactiveResilience4JCircuitBreakerFactory;
import org.springframework.cloud.client.circuitbreaker.Customizer;
import org.springframework.cloud.client.loadbalancer.reactive.ReactorLoadBalancerExchangeFilterFunction;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.web.reactive.function.client.WebClient;

import com.webhook.platform.common.security.RsaPublicKeyParser;
import com.webhook.platform.gateway.auth.GatewayClientException;

import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.timelimiter.TimeLimiterConfig;

@Configuration
public class GatewayConfiguration {

    @Bean
    RSAPublicKey gatewayPublicKey(PlatformGatewayProperties properties) {
        return RsaPublicKeyParser.load(properties.getJwt().getPublicKey(), properties.getJwt().getPublicKeyPath());
    }

    @Bean
    ReactiveJwtDecoder reactiveJwtDecoder(RSAPublicKey gatewayPublicKey, PlatformGatewayProperties properties) {
        NimbusReactiveJwtDecoder decoder = NimbusReactiveJwtDecoder.withPublicKey(gatewayPublicKey).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(properties.getJwt().getIssuer())));
        return decoder;
    }

    @Bean
    WebClient authResolveWebClient(
            ObjectProvider<ReactorLoadBalancerExchangeFilterFunction> loadBalancerFilter,
            PlatformGatewayProperties properties) {
        String baseUri = properties.getAuth().getBaseUri();
        WebClient.Builder builder = WebClient.builder().baseUrl(baseUri);
        if (baseUri.startsWith("lb://")) {
            loadBalancerFilter.ifAvailable(builder::filter);
        }
        return builder.build();
    }

    @Bean
    Customizer<ReactiveResilience4JCircuitBreakerFactory> authResolveCircuitBreakerCustomizer() {
        return factory -> factory.configure(
                builder -> builder
                        .circuitBreakerConfig(CircuitBreakerConfig.custom()
                                .slidingWindowSize(10)
                                .failureRateThreshold(50)
                                .waitDurationInOpenState(Duration.ofSeconds(10))
                                .ignoreExceptions(GatewayClientException.class)
                                .build())
                        .timeLimiterConfig(TimeLimiterConfig.custom()
                                .timeoutDuration(Duration.ofSeconds(2))
                                .build()),
                "authResolve");
    }
}
