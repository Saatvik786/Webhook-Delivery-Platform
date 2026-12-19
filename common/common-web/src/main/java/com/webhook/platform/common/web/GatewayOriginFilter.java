package com.webhook.platform.common.web;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Rejects requests that did not pass through the API Gateway.
 *
 * <p>Off unless {@code platform.gateway-origin.enabled=true}. It is meant for deployments where a
 * service has its own public address (the free cloud demo); in local Docker Compose the services
 * are not published, so the filter stays disabled. The Gateway sets {@link #HEADER} on every routed
 * request, replacing any value a client sent.
 *
 * <p>Exempt paths:
 * <ul>
 *   <li>{@code GET/HEAD /actuator/health} and {@code /actuator/info}: platform health checks.
 *       Health details are never shown and no other actuator endpoint is exposed.</li>
 *   <li>{@code /internal/**}: called by the Gateway directly (not through a route). In Auth these
 *       paths are protected by {@code X-Internal-Gateway-Secret}; other services have no
 *       {@code /internal} endpoints and their Spring Security rules reject such requests.</li>
 * </ul>
 *
 * <p>This filter does not replace JWT verification, API-key exchange or tenant isolation; it only
 * stops callers from bypassing the Gateway's rate limits and header sanitizing.
 */
@Component
@ConditionalOnProperty(name = "platform.gateway-origin.enabled", havingValue = "true")
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class GatewayOriginFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Gateway-Origin";

    private static final String FORBIDDEN_BODY =
            "{\"title\":\"Forbidden\",\"status\":403,\"detail\":\"Requests must be sent through the API gateway\"}";

    private final byte[] expected;

    /**
     * @param secret {@code platform.gateway-origin.secret}, or the {@code GATEWAY_ORIGIN_SECRET}
     *     environment variable. Enable with {@code PLATFORM_GATEWAY_ORIGIN_ENABLED=true}.
     */
    public GatewayOriginFilter(
            @Value("${platform.gateway-origin.secret:${GATEWAY_ORIGIN_SECRET:}}") String secret) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException(
                    "platform.gateway-origin.enabled=true requires platform.gateway-origin.secret (GATEWAY_ORIGIN_SECRET)");
        }
        this.expected = secret.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = normalizedPath(request);
        // Exempt only plain paths: the raw URI must equal the normalized one, so encoded
        // characters, ".." segments and ";" path parameters never qualify for an exemption.
        if (!path.equals(rawPath(request))) {
            return false;
        }
        if (path.startsWith("/internal/")) {
            return true;
        }
        String method = request.getMethod();
        boolean readOnly = "GET".equals(method) || "HEAD".equals(method);
        return readOnly && ("/actuator/health".equals(path) || "/actuator/info".equals(path));
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String provided = request.getHeader(HEADER);
        if (provided == null || !MessageDigest.isEqual(expected, provided.getBytes(StandardCharsets.UTF_8))) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            response.getWriter().write(FORBIDDEN_BODY);
            return;
        }
        filterChain.doFilter(request, response);
    }

    /**
     * The decoded, normalized path the container dispatches on (servlet path plus path info), not
     * the raw request URI, so encoded or {@code ..} segments cannot make a protected path look exempt.
     */
    private static String normalizedPath(HttpServletRequest request) {
        String servletPath = request.getServletPath() == null ? "" : request.getServletPath();
        String pathInfo = request.getPathInfo() == null ? "" : request.getPathInfo();
        return servletPath + pathInfo;
    }

    private static String rawPath(HttpServletRequest request) {
        String uri = request.getRequestURI() == null ? "" : request.getRequestURI();
        String contextPath = request.getContextPath() == null ? "" : request.getContextPath();
        return uri.startsWith(contextPath) ? uri.substring(contextPath.length()) : uri;
    }
}
