package com.webhook.platform.delivery.work;

import java.net.URI;
import java.time.Instant;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.webhook.platform.delivery.crypto.AesGcmDecryptor;
import com.webhook.platform.delivery.http.CustomerHttpClient;
import com.webhook.platform.delivery.http.ErrorCodes;
import com.webhook.platform.delivery.http.HmacSigner;
import com.webhook.platform.delivery.http.HttpPostResult;
import com.webhook.platform.delivery.http.SsrfBlockedException;
import com.webhook.platform.delivery.http.SsrfUrlValidator;

@Component
public class DeliveryExecutor {

    private static final Logger log = LoggerFactory.getLogger(DeliveryExecutor.class);

    private final SsrfUrlValidator ssrfUrlValidator;
    private final AesGcmDecryptor decryptor;
    private final CustomerHttpClient customerHttpClient;
    private final ObjectMapper objectMapper;

    public DeliveryExecutor(
            SsrfUrlValidator ssrfUrlValidator,
            AesGcmDecryptor decryptor,
            CustomerHttpClient customerHttpClient,
            ObjectMapper objectMapper) {
        this.ssrfUrlValidator = ssrfUrlValidator;
        this.decryptor = decryptor;
        this.customerHttpClient = customerHttpClient;
        this.objectMapper = objectMapper;
    }

    public HttpPostResult execute(ClaimedAttempt claim) {
        URI uri;
        try {
            uri = URI.create(claim.url());
            ssrfUrlValidator.validate(uri);
        } catch (SsrfBlockedException | IllegalArgumentException ex) {
            log.info(
                    "SSRF blocked deliveryId={} endpointId={} host={}",
                    claim.deliveryId(),
                    claim.endpointId(),
                    hostOf(claim.url()));
            return HttpPostResult.fail(null, ErrorCodes.SSRF_BLOCKED, ex.getMessage(), 0);
        }
        byte[] secret = decryptor.decrypt(claim.secret());
        try {
            String body = objectMapper.writeValueAsString(claim.payload());
            String timestamp = String.valueOf(Instant.now().getEpochSecond());
            String signature = HmacSigner.sha256Hex(secret, timestamp, body);
            Map<String, String> headers = new LinkedHashMap<>();
            headers.put("X-Webhook-Timestamp", timestamp);
            headers.put("X-Webhook-Signature", "sha256=" + signature);
            headers.put(
                    "X-Webhook-Idempotency-Key",
                    claim.eventId() + ":" + claim.endpointId() + ":" + claim.replayGeneration());
            log.info(
                    "POSTing webhook deliveryId={} tenantId={} endpointId={} generation={} attemptNo={} host={}",
                    claim.deliveryId(),
                    claim.tenantId(),
                    claim.endpointId(),
                    claim.replayGeneration(),
                    claim.attemptNo(),
                    uri.getHost());
            return customerHttpClient.post(uri, body, headers, claim.timeoutMs());
        } catch (Exception ex) {
            return HttpPostResult.fail(null, ErrorCodes.CONNECTION, ex.getClass().getSimpleName(), 0);
        } finally {
            Arrays.fill(secret, (byte) 0);
        }
    }

    private static String hostOf(String url) {
        try {
            return URI.create(url).getHost();
        } catch (Exception ex) {
            return "invalid";
        }
    }
}
