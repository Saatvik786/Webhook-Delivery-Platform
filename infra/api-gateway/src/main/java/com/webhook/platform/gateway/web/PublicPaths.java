package com.webhook.platform.gateway.web;

public final class PublicPaths {

    private PublicPaths() {
    }

    public static boolean isUnauthenticated(String path) {
        return isActuatorOrHealth(path) || isAuthPublic(path) || "/api/v1/jwks".equals(path);
    }

    public static boolean isActuatorOrHealth(String path) {
        return path.startsWith("/actuator") || path.startsWith("/health/");
    }

    public static boolean isAuthPublic(String path) {
        return "/api/v1/auth/register".equals(path)
                || "/api/v1/auth/login".equals(path)
                || "/api/v1/auth/refresh".equals(path);
    }
}
