package com.webhook.platform.delivery.http;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ErrorSanitizerTest {

    @Test
    void stripsQueryAuthAndEmail() {
        String cleaned = ErrorSanitizer.sanitize(
                "failed https://hooks.example/x?token=abc Authorization: Bearer aaaa.bbbb.cccc cookie=secret user@x.test");
        assertThat(cleaned).doesNotContain("token=abc").doesNotContain("user@x.test").doesNotContain("Bearer aaaa");
    }
}
