package com.webhook.platform.auth.token;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TokenHasherTest {

    @Test
    void hashesRefreshTokensWithSha256() {
        TokenHasher hasher = new TokenHasher();
        String hash = hasher.hash("refresh-token-value");
        assertThat(hash).hasSize(64);
        assertThat(hasher.hash("refresh-token-value")).isEqualTo(hash);
        assertThat(hasher.hash("other")).isNotEqualTo(hash);
    }
}
