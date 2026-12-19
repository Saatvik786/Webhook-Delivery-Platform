package com.webhook.platform.gateway.filter;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import com.webhook.platform.gateway.web.GatewayHeaders;

import reactor.core.publisher.Mono;

@Component
public class HeaderSanitizingGatewayFilter implements GlobalFilter, Ordered {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest sanitized = exchange.getRequest()
                .mutate()
                .headers(headers -> {
                    headers.remove(GatewayHeaders.TENANT_ID);
                    headers.remove(GatewayHeaders.INTERNAL_GATEWAY_SECRET);
                })
                .build();
        return chain.filter(exchange.mutate().request(sanitized).build());
    }

    @Override
    public int getOrder() {
        return -200;
    }
}
