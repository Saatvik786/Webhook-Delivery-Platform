package com.webhook.platform.gateway.filter;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import com.webhook.platform.common.security.JwtClaimNames;
import com.webhook.platform.gateway.auth.GatewayClientException;
import com.webhook.platform.gateway.auth.JwtValidator;
import com.webhook.platform.gateway.config.PlatformGatewayProperties;
import com.webhook.platform.gateway.web.GatewayRequestAttributes;
import com.webhook.platform.gateway.web.ProblemResponses;
import com.webhook.platform.gateway.web.PublicPaths;

import reactor.core.publisher.Mono;

@Component
public class JwtAuthenticationFilter implements GlobalFilter, Ordered {

    private final JwtValidator jwtValidator;
    private final ProblemResponses problems;
    private final int defaultTenantLimit;

    public JwtAuthenticationFilter(
            JwtValidator jwtValidator, ProblemResponses problems, PlatformGatewayProperties properties) {
        this.jwtValidator = jwtValidator;
        this.problems = problems;
        this.defaultTenantLimit = properties.getRateLimit().getTenantDefaultPerMinute();
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getPath().value();
        if (HttpMethod.OPTIONS.equals(exchange.getRequest().getMethod()) || PublicPaths.isUnauthenticated(path)) {
            return chain.filter(exchange);
        }
        String authorization = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authorization == null || !authorization.startsWith("Bearer ") || authorization.length() < 8) {
            return problems.write(exchange, HttpStatus.UNAUTHORIZED, "Missing or invalid credentials");
        }
        String token = authorization.substring("Bearer ".length()).trim();
        return jwtValidator
                .validate(token)
                .flatMap(jwt -> continueWithJwt(exchange, chain, jwt))
                .onErrorResume(
                        GatewayClientException.class,
                        ex -> problems.write(exchange, ex.status(), ex.title(), ex.detail()));
    }

    private Mono<Void> continueWithJwt(ServerWebExchange exchange, GatewayFilterChain chain, Jwt jwt) {
        String tenantId = jwt.getClaimAsString(JwtClaimNames.TENANT_ID);
        if (tenantId == null || tenantId.isBlank()) {
            return problems.write(exchange, HttpStatus.UNAUTHORIZED, "Access token is missing tenantId");
        }
        exchange.getAttributes().put(GatewayRequestAttributes.TENANT_ID, tenantId);
        exchange.getAttributes().putIfAbsent(GatewayRequestAttributes.RATE_LIMIT_PER_MINUTE, defaultTenantLimit);
        return chain.filter(exchange);
    }

    @Override
    public int getOrder() {
        return -140;
    }
}
