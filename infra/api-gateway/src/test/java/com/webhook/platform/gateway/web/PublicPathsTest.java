package com.webhook.platform.gateway.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PublicPathsTest {

    @Test
    void loginRegisterRefreshAndHealthSkipJwt() {
        assertThat(PublicPaths.isUnauthenticated("/api/v1/auth/login")).isTrue();
        assertThat(PublicPaths.isUnauthenticated("/api/v1/auth/register")).isTrue();
        assertThat(PublicPaths.isUnauthenticated("/api/v1/auth/refresh")).isTrue();
        assertThat(PublicPaths.isUnauthenticated("/api/v1/jwks")).isTrue();
        assertThat(PublicPaths.isUnauthenticated("/health/auth")).isTrue();
        assertThat(PublicPaths.isUnauthenticated("/actuator/health")).isTrue();
        assertThat(PublicPaths.isUnauthenticated("/api/v1/me")).isFalse();
        assertThat(PublicPaths.isUnauthenticated("/api/v1/endpoints/1")).isFalse();
        assertThat(PublicPaths.isAuthPublic("/api/v1/auth/login")).isTrue();
        assertThat(PublicPaths.isAuthPublic("/api/v1/me")).isFalse();
    }
}
