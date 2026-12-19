package com.webhook.platform.gateway.auth;

import org.springframework.cloud.client.circuitbreaker.ReactiveCircuitBreaker;
import org.springframework.cloud.client.circuitbreaker.ReactiveCircuitBreakerFactory;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import com.webhook.platform.gateway.config.PlatformGatewayProperties;
import com.webhook.platform.gateway.web.GatewayHeaders;

import reactor.core.publisher.Mono;

@Component
public class AuthApiKeyResolveClient {

    private final WebClient webClient;
    private final ReactiveCircuitBreaker circuitBreaker;
    private final String internalSecret;

    public AuthApiKeyResolveClient(
            WebClient authResolveWebClient,
            ReactiveCircuitBreakerFactory<?, ?> circuitBreakerFactory,
            PlatformGatewayProperties properties) {
        this.webClient = authResolveWebClient;
        this.circuitBreaker = circuitBreakerFactory.create("authResolve");
        this.internalSecret = properties.getInternalGatewaySecret();
        if (this.internalSecret == null || this.internalSecret.isBlank()) {
            throw new IllegalStateException("INTERNAL_GATEWAY_SECRET must be set");
        }
    }

    public Mono<CachedApiKeyJwt> resolve(String keyHash) {
        Mono<CachedApiKeyJwt> call = webClient
                .post()
                .uri("/internal/api-keys/resolve")
                .header(GatewayHeaders.INTERNAL_GATEWAY_SECRET, internalSecret)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(new ResolveRequest(keyHash))
                .retrieve()
                .onStatus(
                        status -> status.value() == 401 || status.value() == 403,
                        response -> Mono.error(GatewayClientException.unauthorized("Invalid API key")))
                .onStatus(HttpStatusCode::is4xxClientError, response -> Mono.error(
                        GatewayClientException.unauthorized("Invalid API key")))
                .onStatus(HttpStatusCode::is5xxServerError, response -> Mono.error(new AuthUnavailableException()))
                .bodyToMono(ResolveResponse.class)
                .map(body -> new CachedApiKeyJwt(body.accessToken(), body.rateLimitPerMinute()));
        return circuitBreaker.run(call, throwable -> Mono.error(mapFallback(throwable)));
    }

    private static Throwable mapFallback(Throwable throwable) {
        if (throwable instanceof GatewayClientException || throwable instanceof AuthUnavailableException) {
            return throwable;
        }
        return new AuthUnavailableException(throwable);
    }

    private record ResolveRequest(String keyHash) {
    }

    private record ResolveResponse(String accessToken, long expiresIn, int rateLimitPerMinute) {
    }
}
