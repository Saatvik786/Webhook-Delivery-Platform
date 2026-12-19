package com.webhook.platform.gateway.filter;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import com.webhook.platform.gateway.auth.AuthApiKeyResolveClient;
import com.webhook.platform.gateway.auth.AuthUnavailableException;
import com.webhook.platform.gateway.auth.CachedApiKeyJwt;
import com.webhook.platform.gateway.auth.GatewayClientException;
import com.webhook.platform.gateway.cache.ApiKeyTokenCache;
import com.webhook.platform.gateway.crypto.ApiKeyHasher;
import com.webhook.platform.gateway.web.GatewayHeaders;
import com.webhook.platform.gateway.web.GatewayRequestAttributes;
import com.webhook.platform.gateway.web.ProblemResponses;
import com.webhook.platform.gateway.web.PublicPaths;

import reactor.core.publisher.Mono;

@Component
public class ApiKeyAuthenticationFilter implements GlobalFilter, Ordered {

    private final ApiKeyHasher hasher;
    private final ApiKeyTokenCache cache;
    private final AuthApiKeyResolveClient resolveClient;
    private final ProblemResponses problems;

    public ApiKeyAuthenticationFilter(
            ApiKeyHasher hasher,
            ApiKeyTokenCache cache,
            AuthApiKeyResolveClient resolveClient,
            ProblemResponses problems) {
        this.hasher = hasher;
        this.cache = cache;
        this.resolveClient = resolveClient;
        this.problems = problems;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getPath().value();
        if (PublicPaths.isUnauthenticated(path)) {
            return chain.filter(exchange);
        }
        String apiKey = exchange.getRequest().getHeaders().getFirst(GatewayHeaders.API_KEY);
        String authorization = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        boolean hasBearer = authorization != null && authorization.startsWith("Bearer ");
        boolean hasApiKey = apiKey != null && !apiKey.isBlank();
        if (hasApiKey && hasBearer) {
            return problems.write(
                    exchange,
                    GatewayClientException.badRequest("Send either Authorization or X-API-Key, not both").status(),
                    "Send either Authorization or X-API-Key, not both");
        }
        if (!hasApiKey) {
            return chain.filter(exchange);
        }
        String keyHash = hasher.hash(apiKey);
        return cache.get(keyHash)
                .switchIfEmpty(Mono.defer(() -> resolveClient.resolve(keyHash).flatMap(resolved -> cache.put(keyHash, resolved))))
                .flatMap(resolved -> continueWithToken(exchange, chain, resolved))
                .onErrorResume(GatewayClientException.class, ex -> problems.write(exchange, ex.status(), ex.title(), ex.detail()))
                .onErrorResume(AuthUnavailableException.class, ex ->
                        problems.write(exchange, org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage()));
    }

    private Mono<Void> continueWithToken(ServerWebExchange exchange, GatewayFilterChain chain, CachedApiKeyJwt resolved) {
        exchange.getAttributes().put(GatewayRequestAttributes.RATE_LIMIT_PER_MINUTE, resolved.rateLimitPerMinute());
        ServerHttpRequest mutated = exchange.getRequest()
                .mutate()
                .headers(headers -> {
                    headers.remove(GatewayHeaders.API_KEY);
                    headers.set(HttpHeaders.AUTHORIZATION, "Bearer " + resolved.accessToken());
                })
                .build();
        return chain.filter(exchange.mutate().request(mutated).build());
    }

    @Override
    public int getOrder() {
        return -150;
    }
}
