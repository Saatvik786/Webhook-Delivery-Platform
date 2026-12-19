package com.webhook.platform.delivery;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.webhook.platform.common.amqp.AmqpNames;
import com.webhook.platform.common.amqp.MessageEnvelope;
import com.webhook.platform.delivery.http.ErrorCodes;
import com.webhook.platform.delivery.http.HmacSigner;
import com.webhook.platform.delivery.outbox.OutboxEvent;
import com.webhook.platform.delivery.outbox.OutboxEventRepository;
import com.webhook.platform.delivery.projection.EndpointProjection;
import com.webhook.platform.delivery.projection.EndpointProjectionId;
import com.webhook.platform.delivery.projection.EndpointProjectionRepository;
import com.webhook.platform.delivery.support.FakeCustomerHttpClient;
import com.webhook.platform.delivery.support.TestSecrets;
import com.webhook.platform.delivery.work.AttemptStatus;
import com.webhook.platform.delivery.work.ClaimedAttempt;
import com.webhook.platform.delivery.work.Delivery;
import com.webhook.platform.delivery.work.DeliveryAttempt;
import com.webhook.platform.delivery.work.DeliveryAttemptRepository;
import com.webhook.platform.delivery.work.DeliveryExecutor;
import com.webhook.platform.delivery.work.DeliveryRepository;
import com.webhook.platform.delivery.work.DeliveryStatus;
import com.webhook.platform.delivery.work.DeliverySweeper;
import com.webhook.platform.delivery.work.DeliveryWorkService;
import com.webhook.platform.delivery.work.LeaseService;

@SpringBootTest
@ActiveProfiles("test")
@Import(DeliveryWorkerIT.FakeHttpConfig.class)
@Testcontainers(disabledWithoutDocker = true)
class DeliveryWorkerIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Container
    @ServiceConnection
    static RabbitMQContainer rabbit = new RabbitMQContainer("rabbitmq:3.13-alpine");

    @TestConfiguration
    static class FakeHttpConfig {
        @Bean
        @Primary
        FakeCustomerHttpClient fakeCustomerHttpClient() {
            return new FakeCustomerHttpClient();
        }
    }

    @Autowired
    ObjectMapper objectMapper;

    @Autowired
    RabbitTemplate rabbitTemplate;

    @Autowired
    FakeCustomerHttpClient fakeHttp;

    @Autowired
    DeliveryWorkService deliveryWorkService;

    @Autowired
    DeliveryRepository deliveryRepository;

    @Autowired
    DeliveryAttemptRepository attemptRepository;

    @Autowired
    EndpointProjectionRepository endpointProjectionRepository;

    @Autowired
    OutboxEventRepository outboxEventRepository;

    @Autowired
    LeaseService leaseService;

    @Autowired
    DeliveryExecutor deliveryExecutor;

    @Autowired
    DeliverySweeper deliverySweeper;

    @Autowired
    UUID deliveryWorkerId;

    @BeforeEach
    void resetFake() {
        fakeHttp.posts().clear();
        fakeHttp.setStatus(200);
        fakeHttp.blockOn(null);
    }

    @Test
    void deliversOnceWithHmacAndReplayIncrementsGeneration() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID endpointId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        projectReady(tenantId, endpointId, "https://hooks.example.test/orders", 1, 5, "whsec_it");
        publish(
                AmqpNames.TOPIC_EXCHANGE,
                AmqpNames.DELIVERY_REQUESTED,
                tenantId,
                requestedPayload(eventId, endpointId, "order.created", Map.of("orderId", "9")));

        await(() -> deliveryRepository
                .findByTenantIdAndEventIdAndEndpointId(tenantId, eventId, endpointId)
                .filter(d -> d.getStatus() == DeliveryStatus.SUCCESS)
                .isPresent());
        assertThat(fakeHttp.posts()).hasSize(1);
        var posted = fakeHttp.posts().getFirst();
        assertThat(posted.headers()).containsKeys("X-Webhook-Timestamp", "X-Webhook-Signature", "X-Webhook-Idempotency-Key");
        assertThat(posted.headers().get("X-Webhook-Idempotency-Key"))
                .isEqualTo(eventId + ":" + endpointId + ":0");
        String timestamp = posted.headers().get("X-Webhook-Timestamp");
        String expected = "sha256="
                + HmacSigner.sha256Hex("whsec_it".getBytes(StandardCharsets.UTF_8), timestamp, posted.body());
        assertThat(posted.headers().get("X-Webhook-Signature")).isEqualTo(expected);
        assertThat(posted.body()).contains("orderId");

        Delivery delivery = deliveryRepository
                .findByTenantIdAndEventIdAndEndpointId(tenantId, eventId, endpointId)
                .orElseThrow();
        assertThat(outboxEventRepository.findByTenantIdOrderByIdAsc(tenantId))
                .extracting(OutboxEvent::getRoutingKey)
                .contains(AmqpNames.DELIVERY_SUCCEEDED);

        publish(
                AmqpNames.TOPIC_EXCHANGE,
                AmqpNames.DELIVERY_REPLAY_REQUESTED,
                tenantId,
                replayPayload(eventId, endpointId, UUID.randomUUID(), "order.created", Map.of("orderId", "9")));
        await(() -> deliveryRepository
                .findById(delivery.getId())
                .filter(d -> d.getReplayGeneration() == 1 && d.getStatus() == DeliveryStatus.SUCCESS)
                .isPresent());
        assertThat(fakeHttp.posts()).hasSize(2);
        assertThat(fakeHttp.posts().get(1).headers().get("X-Webhook-Idempotency-Key"))
                .isEqualTo(eventId + ":" + endpointId + ":1");
    }

    @Test
    void replayIsNoOpWhileInFlightAndDuplicateReplayIdDoesNotStack() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID endpointId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        projectReady(tenantId, endpointId, "https://hooks.example.test/orders", 1, 5, "whsec_it");
        CountDownLatch gate = new CountDownLatch(1);
        fakeHttp.blockOn(gate);
        var executor = Executors.newSingleThreadExecutor();
        Future<?> inFlight = executor.submit(() -> deliveryWorkService.onDeliveryRequested(envelope(
                tenantId, AmqpNames.DELIVERY_REQUESTED, requestedPayload(eventId, endpointId, "order.created", Map.of()))));
        await(() -> !fakeHttp.posts().isEmpty());
        UUID replayId = UUID.randomUUID();
        deliveryWorkService.onReplayRequested(envelope(
                tenantId,
                AmqpNames.DELIVERY_REPLAY_REQUESTED,
                replayPayload(eventId, endpointId, replayId, "order.created", Map.of())));
        Delivery during = deliveryRepository
                .findByTenantIdAndEventIdAndEndpointId(tenantId, eventId, endpointId)
                .orElseThrow();
        assertThat(during.getReplayGeneration()).isZero();
        assertThat(during.isInFlight()).isTrue();
        deliveryWorkService.onReplayRequested(envelope(
                tenantId,
                AmqpNames.DELIVERY_REPLAY_REQUESTED,
                replayPayload(eventId, endpointId, replayId, "order.created", Map.of())));
        gate.countDown();
        inFlight.get(10, TimeUnit.SECONDS);
        executor.shutdownNow();
        Delivery done = deliveryRepository.findById(during.getId()).orElseThrow();
        assertThat(done.getReplayGeneration()).isZero();
        assertThat(done.getStatus()).isEqualTo(DeliveryStatus.SUCCESS);
        assertThat(fakeHttp.posts()).hasSize(1);
    }

    @Test
    void uniqueClaimLoserDoesNotPostAndZombieCasCannotMarkSuccess() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID endpointId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        projectReady(tenantId, endpointId, "https://hooks.example.test/orders", 1, 5, "whsec_it");
        Delivery delivery = deliveryRepository.saveAndFlush(new Delivery(
                UUID.randomUUID(), tenantId, eventId, endpointId, "order.created", Map.of("a", 1), 5, Instant.now()));
        attemptRepository.saveAndFlush(new DeliveryAttempt(
                UUID.randomUUID(),
                delivery.getId(),
                tenantId,
                0,
                1,
                UUID.randomUUID(),
                UUID.randomUUID(),
                Instant.now().plusSeconds(30),
                Instant.now()));
        deliveryWorkService.process(delivery.getId());
        assertThat(fakeHttp.posts()).isEmpty();
        assertThat(deliveryRepository.findById(delivery.getId()).orElseThrow().getStatus())
                .isEqualTo(DeliveryStatus.PENDING);

        Delivery second = deliveryRepository.saveAndFlush(new Delivery(
                UUID.randomUUID(),
                tenantId,
                UUID.randomUUID(),
                endpointId,
                "order.created",
                Map.of("a", 1),
                5,
                Instant.now()));
        ClaimedAttempt claimed = leaseService.claim(second.getId()).orElseThrow();
        var result = deliveryExecutor.execute(claimed);
        assertThat(result.success()).isTrue();
        ClaimedAttempt zombie = new ClaimedAttempt(
                claimed.attemptId(),
                claimed.deliveryId(),
                claimed.tenantId(),
                claimed.eventId(),
                claimed.endpointId(),
                claimed.replayGeneration(),
                claimed.attemptNo(),
                claimed.workerId(),
                UUID.randomUUID(),
                claimed.url(),
                claimed.secret(),
                claimed.payload(),
                claimed.timeoutMs());
        assertThat(leaseService.complete(zombie, result)).isFalse();
        assertThat(deliveryRepository.findById(second.getId()).orElseThrow().getStatus())
                .isNotEqualTo(DeliveryStatus.SUCCESS);
        assertThat(leaseService.complete(claimed, result)).isTrue();
        assertThat(deliveryRepository.findById(second.getId()).orElseThrow().getStatus())
                .isEqualTo(DeliveryStatus.SUCCESS);
    }

    @Test
    void sweeperExpiresStolenLeaseAndTenantIsolationOnProjections() throws Exception {
        UUID tenantA = UUID.randomUUID();
        UUID tenantB = UUID.randomUUID();
        UUID endpointId = UUID.randomUUID();
        projectReady(tenantA, endpointId, "https://hooks.example.test/a", 1, 2, "whsec_a");
        UUID eventB = UUID.randomUUID();
        publish(
                AmqpNames.TOPIC_EXCHANGE,
                AmqpNames.DELIVERY_REQUESTED,
                tenantB,
                requestedPayload(eventB, endpointId, "order.created", Map.of("x", 1)));
        await(() -> deliveryRepository
                .findByTenantIdAndEventIdAndEndpointId(tenantB, eventB, endpointId)
                .filter(d -> d.getStatus() == DeliveryStatus.PENDING || d.getStatus() == DeliveryStatus.EXHAUSTED)
                .isPresent());
        Delivery foreign = deliveryRepository
                .findByTenantIdAndEventIdAndEndpointId(tenantB, eventB, endpointId)
                .orElseThrow();
        assertThat(foreign.getLastErrorCode()).isIn(ErrorCodes.PROJECTION_NOT_READY, null);
        assertThat(fakeHttp.posts()).isEmpty();
        assertThat(endpointProjectionRepository.findByTenantIdAndEndpointId(tenantB, endpointId)).isEmpty();

        Delivery leased = deliveryRepository.saveAndFlush(new Delivery(
                UUID.randomUUID(),
                tenantA,
                UUID.randomUUID(),
                endpointId,
                "order.created",
                Map.of("k", 1),
                5,
                Instant.now()));
        DeliveryAttempt expired = new DeliveryAttempt(
                UUID.randomUUID(),
                leased.getId(),
                tenantA,
                0,
                1,
                deliveryWorkerId,
                UUID.randomUUID(),
                Instant.now().minusSeconds(5),
                Instant.now().minusSeconds(10));
        attemptRepository.saveAndFlush(expired);
        int n = deliverySweeper.expireLeases();
        assertThat(n).isGreaterThanOrEqualTo(1);
        assertThat(attemptRepository.findById(expired.getId()).orElseThrow().getStatus()).isEqualTo(AttemptStatus.FAILED);
        Delivery afterSweep = deliveryRepository.findById(leased.getId()).orElseThrow();
        assertThat(afterSweep.getLastErrorCode()).isEqualTo(ErrorCodes.LEASE_EXPIRED);
        assertThat(afterSweep.getStatus()).isIn(DeliveryStatus.RETRYING, DeliveryStatus.EXHAUSTED);
    }

    @Test
    void prepareRetryThenSecretAllowsPostAndStaleSecretIsIgnored() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID endpointId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        publish(
                AmqpNames.TOPIC_EXCHANGE,
                AmqpNames.ENDPOINT_UPSERTED,
                tenantId,
                configPayload(tenantId, endpointId, "https://hooks.example.test/orders", "ACTIVE", 3, 1));
        await(() -> endpointProjectionRepository
                .findById(new EndpointProjectionId(tenantId, endpointId))
                .filter(EndpointProjection::isActive)
                .isPresent());
        publish(
                AmqpNames.TOPIC_EXCHANGE,
                AmqpNames.DELIVERY_REQUESTED,
                tenantId,
                requestedPayload(eventId, endpointId, "order.created", Map.of("n", 1)));
        await(() -> deliveryRepository
                .findByTenantIdAndEventIdAndEndpointId(tenantId, eventId, endpointId)
                .filter(d -> d.getPrepareRetryCount() >= 1)
                .isPresent());
        assertThat(fakeHttp.posts()).isEmpty();

        publish(
                AmqpNames.SECRETS_EXCHANGE,
                AmqpNames.ENDPOINT_SECRET_PROJECTED,
                tenantId,
                TestSecrets.secretPayload(tenantId, endpointId, 2, "whsec_later"));
        await(() -> endpointProjectionRepository
                .findByTenantIdAndEndpointId(tenantId, endpointId)
                .filter(ep -> ep.getSecretVersion() == 2)
                .isPresent());
        publish(
                AmqpNames.SECRETS_EXCHANGE,
                AmqpNames.ENDPOINT_SECRET_PROJECTED,
                tenantId,
                TestSecrets.secretPayload(tenantId, endpointId, 1, "whsec_stale"));
        Thread.sleep(200);
        assertThat(endpointProjectionRepository
                        .findByTenantIdAndEndpointId(tenantId, endpointId)
                        .orElseThrow()
                        .getSecretVersion())
                .isEqualTo(2);

        Delivery delivery = deliveryRepository
                .findByTenantIdAndEventIdAndEndpointId(tenantId, eventId, endpointId)
                .orElseThrow();
        deliveryWorkService.process(delivery.getId());
        await(() -> deliveryRepository.findById(delivery.getId()).filter(d -> d.getStatus() == DeliveryStatus.SUCCESS).isPresent());
        assertThat(fakeHttp.posts()).hasSize(1);
        String timestamp = fakeHttp.posts().getFirst().headers().get("X-Webhook-Timestamp");
        String expected = "sha256="
                + HmacSigner.sha256Hex(
                        "whsec_later".getBytes(StandardCharsets.UTF_8),
                        timestamp,
                        fakeHttp.posts().getFirst().body());
        assertThat(fakeHttp.posts().getFirst().headers().get("X-Webhook-Signature")).isEqualTo(expected);
    }

    @Test
    void nonRetryable4xxExhaustsAndRedirectIsFailedAttempt() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID endpointId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        projectReady(tenantId, endpointId, "https://hooks.example.test/gone", 1, 5, "whsec_it");
        fakeHttp.setStatus(410);
        publish(
                AmqpNames.TOPIC_EXCHANGE,
                AmqpNames.DELIVERY_REQUESTED,
                tenantId,
                requestedPayload(eventId, endpointId, "order.created", Map.of()));
        await(() -> deliveryRepository
                .findByTenantIdAndEventIdAndEndpointId(tenantId, eventId, endpointId)
                .filter(d -> d.getStatus() == DeliveryStatus.EXHAUSTED)
                .isPresent());
        assertThat(fakeHttp.posts()).hasSize(1);
        assertThat(deliveryRepository
                        .findByTenantIdAndEventIdAndEndpointId(tenantId, eventId, endpointId)
                        .orElseThrow()
                        .getLastErrorCode())
                .isEqualTo(ErrorCodes.HTTP_STATUS);

        fakeHttp.posts().clear();
        fakeHttp.setStatus(302);
        UUID event2 = UUID.randomUUID();
        publish(
                AmqpNames.TOPIC_EXCHANGE,
                AmqpNames.DELIVERY_REQUESTED,
                tenantId,
                requestedPayload(event2, endpointId, "order.created", Map.of()));
        await(() -> deliveryRepository
                .findByTenantIdAndEventIdAndEndpointId(tenantId, event2, endpointId)
                .filter(d -> d.getLastErrorCode() != null)
                .isPresent());
        assertThat(deliveryRepository
                        .findByTenantIdAndEventIdAndEndpointId(tenantId, event2, endpointId)
                        .orElseThrow()
                        .getLastErrorCode())
                .isEqualTo(ErrorCodes.REDIRECT_DISALLOWED);
    }

    private void projectReady(
            UUID tenantId, UUID endpointId, String url, long configVersion, int maxRetries, String plaintext)
            throws Exception {
        publish(
                AmqpNames.TOPIC_EXCHANGE,
                AmqpNames.ENDPOINT_UPSERTED,
                tenantId,
                configPayload(tenantId, endpointId, url, "ACTIVE", maxRetries, configVersion));
        publish(
                AmqpNames.SECRETS_EXCHANGE,
                AmqpNames.ENDPOINT_SECRET_PROJECTED,
                tenantId,
                TestSecrets.secretPayload(tenantId, endpointId, 1, plaintext));
        await(() -> endpointProjectionRepository
                .findByTenantIdAndEndpointId(tenantId, endpointId)
                .filter(EndpointProjection::isHttpReady)
                .isPresent());
    }

    private void publish(String exchange, String routingKey, UUID tenantId, Map<String, Object> payload)
            throws Exception {
        MessageEnvelope envelope = envelope(tenantId, routingKey, payload);
        rabbitTemplate.send(
                exchange,
                routingKey,
                MessageBuilder.withBody(objectMapper.writeValueAsBytes(envelope))
                        .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                        .setMessageId(envelope.messageId().toString())
                        .build());
    }

    private MessageEnvelope envelope(UUID tenantId, String type, Map<String, Object> payload) {
        return new MessageEnvelope(UUID.randomUUID(), tenantId, type, Instant.now(), payload);
    }

    private static Map<String, Object> configPayload(
            UUID tenantId, UUID endpointId, String url, String status, int maxRetries, long version) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("endpointId", endpointId.toString());
        payload.put("tenantId", tenantId.toString());
        payload.put("url", url);
        payload.put("status", status);
        payload.put("timeoutMs", 2000);
        payload.put("maxRetries", maxRetries);
        payload.put("configVersion", version);
        return payload;
    }

    private static Map<String, Object> requestedPayload(
            UUID eventId, UUID endpointId, String eventType, Map<String, Object> payload) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("eventId", eventId.toString());
        body.put("endpointId", endpointId.toString());
        body.put("eventType", eventType);
        body.put("payload", payload);
        body.put("replayGeneration", 0);
        return body;
    }

    private static Map<String, Object> replayPayload(
            UUID eventId, UUID endpointId, UUID replayId, String eventType, Map<String, Object> payload) {
        Map<String, Object> body = requestedPayload(eventId, endpointId, eventType, payload);
        body.put("replayId", replayId.toString());
        return body;
    }

    private static void await(BooleanSupplier condition) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 8000;
        while (System.currentTimeMillis() < deadline) {
            if (condition.getAsBoolean()) {
                return;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("timed out waiting for condition");
    }
}
