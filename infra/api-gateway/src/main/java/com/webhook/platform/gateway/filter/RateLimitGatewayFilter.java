package com.webhook.platform.gateway.filter;

import java.net.InetSocketAddress;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import com.webhook.platform.gateway.config.PlatformGatewayProperties;
import com.webhook.platform.gateway.ratelimit.RedisFixedWindowRateLimiter;
import com.webhook.platform.gateway.web.GatewayRequestAttributes;
import com.webhook.platform.gateway.web.ProblemResponses;
import com.webhook.platform.gateway.web.PublicPaths;

import reactor.core.publisher.Mono;

@Component
public class RateLimitGatewayFilter implements GlobalFilter, Ordered {

    private final RedisFixedWindowRateLimiter rateLimiter;
    private final ProblemResponses problems;
    private final int ipAuthPerMinute;

    public RateLimitGatewayFilter(
            RedisFixedWindowRateLimiter rateLimiter, ProblemResponses problems, PlatformGatewayProperties properties) {
        this.rateLimiter = rateLimiter;
        this.problems = problems;
        this.ipAuthPerMinute = properties.getRateLimit().getIpAuthPerMinute();
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getPath().value();
        if (HttpMethod.OPTIONS.equals(exchange.getRequest().getMethod())
                || PublicPaths.isActuatorOrHealth(path)
                || "/api/v1/jwks".equals(path)) {
            return chain.filter(exchange);
        }
        String dimension;
        String id;
        int limit;
        if (PublicPaths.isAuthPublic(path)) {
            dimension = "ip";
            id = clientIp(exchange);
            limit = ipAuthPerMinute;
        } else {
            Object tenantId = exchange.getAttribute(GatewayRequestAttributes.TENANT_ID);
            if (tenantId == null) {
                return problems.write(exchange, HttpStatus.UNAUTHORIZED, "Missing or invalid credentials");
            }
            dimension = "tenant";
            id = tenantId.toString();
            Object configured = exchange.getAttribute(GatewayRequestAttributes.RATE_LIMIT_PER_MINUTE);
            limit = configured instanceof Integer value ? value : Integer.parseInt(configured.toString());
        }
        return rateLimiter.tryAcquire(dimension, id, limit).flatMap(allowed -> {
            if (Boolean.FALSE.equals(allowed)) {
                return problems.write(exchange, HttpStatus.TOO_MANY_REQUESTS, "Rate limit exceeded");
            }
            return chain.filter(exchange);
        });
    }

    private static String clientIp(ServerWebExchange exchange) {
        InetSocketAddress remote = exchange.getRequest().getRemoteAddress();
        if (remote == null || remote.getAddress() == null) {
            return "unknown";
        }
        return remote.getAddress().getHostAddress();
    }

    @Override
    public int getOrder() {
        return -100;
    }
}
