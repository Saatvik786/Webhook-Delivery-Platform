package com.webhook.platform.delivery.http;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.InetAddress;
import java.net.URI;

import org.junit.jupiter.api.Test;

class SsrfUrlValidatorTest {

    private final SsrfUrlValidator validator = new SsrfUrlValidator(true);

    @Test
    void rejectsNonHttpsUserinfoAndLocalhost() {
        assertThatThrownBy(() -> validator.validate(URI.create("http://example.com/hook")))
                .isInstanceOf(SsrfBlockedException.class)
                .hasMessageContaining("HTTPS");
        assertThatThrownBy(() -> validator.validate(URI.create("https://user:pass@example.com/hook")))
                .isInstanceOf(SsrfBlockedException.class)
                .hasMessageContaining("userinfo");
        assertThatThrownBy(() -> validator.validate(URI.create("https://localhost/hook")))
                .isInstanceOf(SsrfBlockedException.class)
                .hasMessageContaining("blocked host");
        assertThatThrownBy(() -> validator.validate(URI.create("https://foo.local/hook")))
                .isInstanceOf(SsrfBlockedException.class)
                .hasMessageContaining("blocked host");
    }

    @Test
    void rejectsLoopbackPrivateMetadataAndCgnatLiterals() throws Exception {
        assertBlocked("https://127.0.0.1/hook");
        assertBlocked("https://10.0.0.1/hook");
        assertBlocked("https://192.168.1.8/hook");
        assertBlocked("https://172.16.0.1/hook");
        assertBlocked("https://169.254.169.254/latest/meta-data");
        assertBlocked("https://100.64.0.1/hook");
        assertBlocked("https://[::1]/hook");
        assertThat(validator.isBlocked(InetAddress.getByName("fd00:ec2::254"))).isTrue();
        assertThat(validator.isBlocked(InetAddress.getByName("8.8.8.8"))).isFalse();
    }

    @Test
    void unenforcedStillRequiresHttps() {
        SsrfUrlValidator loose = new SsrfUrlValidator(false);
        assertThatThrownBy(() -> loose.validate(URI.create("http://127.0.0.1/hook")))
                .isInstanceOf(SsrfBlockedException.class);
        assertThat(loose.validate(URI.create("https://hooks.example.test/ok"))).isEmpty();
    }

    private void assertBlocked(String url) {
        assertThatThrownBy(() -> validator.validate(URI.create(url))).isInstanceOf(SsrfBlockedException.class);
    }
}
