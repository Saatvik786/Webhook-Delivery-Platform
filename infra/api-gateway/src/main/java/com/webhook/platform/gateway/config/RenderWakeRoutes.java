package com.webhook.platform.gateway.config;

import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpMethod;

/**
 * Cloud demo only ({@code render} profile): health-only routes for Delivery and Notification.
 *
 * <p>On Render's free plan a service sleeps after 15 minutes without inbound HTTP traffic.
 * Delivery and Notification only consume RabbitMQ messages, so nothing would ever wake them. The
 * dashboard's "Start demo" screen calls these routes through the Gateway, so it never needs the
 * services' own addresses.
 *
 * <p>Each route matches exactly one path and only GET/HEAD, and always rewrites the downstream path
 * to {@code /actuator/health} (status only, details never shown). No Delivery or Notification API
 * is reachable through the Gateway. Local Docker Compose does not use this profile.
 */
@Configuration(proxyBeanMethods = false)
@Profile("render")
public class RenderWakeRoutes {

    @Bean
    RouteLocator renderWakeRouteLocator(RouteLocatorBuilder builder) {
        return builder.routes()
                .route("delivery-health", r -> r.path("/health/delivery")
                        .and()
                        .method(HttpMethod.GET, HttpMethod.HEAD)
                        .filters(f -> f.setPath("/actuator/health"))
                        .uri("lb://DELIVERY-SERVICE"))
                .route("notification-health", r -> r.path("/health/notification")
                        .and()
                        .method(HttpMethod.GET, HttpMethod.HEAD)
                        .filters(f -> f.setPath("/actuator/health"))
                        .uri("lb://NOTIFICATION-SERVICE"))
                .build();
    }
}
