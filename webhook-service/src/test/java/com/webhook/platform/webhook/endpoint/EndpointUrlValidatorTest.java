package com.webhook.platform.webhook.endpoint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class EndpointUrlValidatorTest {

    @Test
    void acceptsHttps() {
        assertThat(EndpointUrlValidator.requireHttpsUrl("https://hooks.example.test/webhook"))
                .startsWith("https://");
    }

    @Test
    void rejectsHttpAndUserinfo() {
        assertThatThrownBy(() -> EndpointUrlValidator.requireHttpsUrl("http://hooks.example.test/webhook"))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("https");
        assertThatThrownBy(() -> EndpointUrlValidator.requireHttpsUrl("https://user:pass@hooks.example.test/webhook"))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("userinfo");
    }
}
