package com.webhook.platform.delivery.http;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.webhook.platform.delivery.crypto.AesGcmDecryptor;
import com.webhook.platform.delivery.crypto.EncryptedSecret;
import com.webhook.platform.delivery.work.ClaimedAttempt;
import com.webhook.platform.delivery.work.DeliveryExecutor;

class DeliveryExecutorSsrfTest {

    @Test
    void blockedUrlDoesNotPost() {
        CustomerHttpClient http = mock(CustomerHttpClient.class);
        DeliveryExecutor executor = new DeliveryExecutor(
                new SsrfUrlValidator(true), mock(AesGcmDecryptor.class), http, new ObjectMapper());
        ClaimedAttempt claim = new ClaimedAttempt(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                0,
                1,
                UUID.randomUUID(),
                UUID.randomUUID(),
                "https://127.0.0.1/hook",
                new EncryptedSecret(new byte[] {1}, new byte[] {2}, new byte[] {3}),
                Map.of("n", 1),
                1000);
        HttpPostResult result = executor.execute(claim);
        assertThat(result.success()).isFalse();
        assertThat(result.errorCode()).isEqualTo(ErrorCodes.SSRF_BLOCKED);
        verifyNoInteractions(http);
    }
}
