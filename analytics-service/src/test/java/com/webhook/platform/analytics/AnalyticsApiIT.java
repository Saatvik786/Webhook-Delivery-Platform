package com.webhook.platform.analytics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.security.KeyPair;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.listener.AbstractMessageListenerContainer;
import org.springframework.amqp.rabbit.listener.RabbitListenerEndpointRegistry;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.webhook.platform.analytics.fact.DeliveryFact;
import com.webhook.platform.analytics.fact.DeliveryFactRepository;
import com.webhook.platform.analytics.fact.FactStatus;
import com.webhook.platform.analytics.support.PemTestKeys;
import com.webhook.platform.analytics.support.TestJwts;
import com.webhook.platform.common.amqp.AmqpNames;
import com.webhook.platform.common.amqp.MessageEnvelope;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class AnalyticsApiIT {

    private static final KeyPair KEY_PAIR = PemTestKeys.generate();

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Container
    @ServiceConnection
    static RabbitMQContainer rabbit = new RabbitMQContainer("rabbitmq:3.13-alpine");

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("analytics.jwt.public-key", () -> PemTestKeys.publicPem(KEY_PAIR));
    }

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    @Autowired
    RabbitTemplate rabbitTemplate;

    @Autowired
    RabbitListenerEndpointRegistry listenerRegistry;

    @Autowired
    DeliveryFactRepository deliveryFactRepository;

    @Test
    void ingestRedactedFactsAndReportTenantScopedOverview() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID otherTenant = UUID.randomUUID();
        UUID endpointA = UUID.randomUUID();
        UUID endpointB = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        String fromTo = "?from=" + today + "&to=" + today;

        Map<String, Object> succeeded = outcome(eventId, endpointA, 0, 1, 200, null, 42);
        succeeded.put("payload", Map.of("orderId", "should-not-appear"));
        succeeded.put("secret", "super-secret");
        publish(AmqpNames.DELIVERY_SUCCEEDED, tenantId, succeeded);
        publish(AmqpNames.DELIVERY_FAILED, tenantId, outcome(eventId, endpointA, 0, 2, 500, "TIMEOUT", 80));
        publish(AmqpNames.DELIVERY_EXHAUSTED, tenantId, outcome(UUID.randomUUID(), endpointB, 1, 5, 410, "HTTP_STATUS", 15));
        publish(AmqpNames.DELIVERY_SUCCEEDED, otherTenant, outcome(UUID.randomUUID(), endpointA, 0, 1, 200, null, 9));

        await(() -> deliveryFactRepository.findByTenantIdOrderByOccurredAtAsc(tenantId).size() >= 3
                && deliveryFactRepository.findByTenantIdOrderByOccurredAtAsc(otherTenant).size() >= 1);

        DeliveryFact fact = deliveryFactRepository.findByTenantIdOrderByOccurredAtAsc(tenantId).stream()
                .filter(row -> FactStatus.SUCCESS.equals(row.getStatus()))
                .findFirst()
                .orElseThrow();
        assertThat(fact.getLatencyMs()).isEqualTo(42);
        assertThat(fact.getHttpStatus()).isEqualTo(200);
        assertThat(deliveryFactRepository.findByTenantIdOrderByOccurredAtAsc(tenantId))
                .allSatisfy(row -> assertThat(row.getErrorCode()).isNotEqualTo("super-secret"));

        JsonNode overview = read(mockMvc.perform(get("/api/v1/analytics/overview" + fromTo)
                        .header("Authorization", bearer(tenantId)))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(overview.path("successCount").asLong()).isEqualTo(1);
        assertThat(overview.path("failedCount").asLong()).isEqualTo(1);
        assertThat(overview.path("exhaustedCount").asLong()).isEqualTo(1);
        assertThat(overview.path("successRate").asDouble()).isEqualTo(0.5);
        assertThat(overview.path("averageLatencyMs").asDouble()).isCloseTo(137.0 / 3.0, within(0.0001));
        String overviewJson = overview.toString();
        assertThat(overviewJson).doesNotContain("orderId").doesNotContain("should-not-appear").doesNotContain("super-secret");

        JsonNode otherOverview = read(mockMvc.perform(get("/api/v1/analytics/overview" + fromTo)
                        .header("Authorization", bearer(otherTenant)))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(otherOverview.path("successCount").asLong()).isEqualTo(1);
        assertThat(otherOverview.path("failedCount").asLong()).isZero();
        assertThat(otherOverview.path("exhaustedCount").asLong()).isZero();

        JsonNode endpoints = read(mockMvc.perform(get("/api/v1/analytics/endpoints" + fromTo)
                        .header("Authorization", bearer(tenantId)))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(endpoints.path("items")).hasSize(2);

        JsonNode endpointADetail = read(mockMvc.perform(get("/api/v1/analytics/endpoints/" + endpointA + fromTo)
                        .header("Authorization", bearer(tenantId)))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(endpointADetail.path("overview").path("successCount").asLong()).isEqualTo(1);
        assertThat(endpointADetail.path("overview").path("failedCount").asLong()).isEqualTo(1);
        assertThat(endpointADetail.path("overview").path("exhaustedCount").asLong()).isZero();
        assertThat(endpointADetail.path("points")).hasSize(1);

        JsonNode timeseries = read(mockMvc.perform(get("/api/v1/analytics/timeseries" + fromTo)
                        .header("Authorization", bearer(tenantId)))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(timeseries.path("points")).hasSize(1);
        assertThat(timeseries.path("points").get(0).path("successCount").asLong()).isEqualTo(1);
    }

    @Test
    void duplicateMessageIsNotDoubleCountedAndJwtIsRequired() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID endpointId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        String fromTo = "?from=" + today + "&to=" + today;
        UUID messageId = UUID.randomUUID();
        Map<String, Object> payload = outcome(eventId, endpointId, 0, 1, 200, null, 10);
        publish(messageId, AmqpNames.DELIVERY_SUCCEEDED, tenantId, payload);
        publish(messageId, AmqpNames.DELIVERY_SUCCEEDED, tenantId, payload);
        await(() -> deliveryFactRepository.findByTenantIdOrderByOccurredAtAsc(tenantId).size() == 1);

        JsonNode overview = read(mockMvc.perform(get("/api/v1/analytics/overview" + fromTo)
                        .header("Authorization", bearer(tenantId)))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(overview.path("successCount").asLong()).isEqualTo(1);

        mockMvc.perform(get("/api/v1/analytics/overview")).andExpect(status().isUnauthorized());

        for (var container : listenerRegistry.getListenerContainers()) {
            if (container instanceof AbstractMessageListenerContainer amlc) {
                assertThat(amlc.getQueueNames())
                        .doesNotContain(AmqpNames.SECRETS_EXCHANGE)
                        .doesNotContain("webhook.secrets")
                        .doesNotContain("delivery.q.secrets");
            }
        }
    }

    private void publish(String routingKey, UUID tenantId, Map<String, Object> payload) throws Exception {
        publish(UUID.randomUUID(), routingKey, tenantId, payload);
    }

    private void publish(UUID messageId, String routingKey, UUID tenantId, Map<String, Object> payload)
            throws Exception {
        MessageEnvelope envelope = new MessageEnvelope(messageId, tenantId, routingKey, Instant.now(), payload);
        rabbitTemplate.send(
                AmqpNames.TOPIC_EXCHANGE,
                routingKey,
                MessageBuilder.withBody(objectMapper.writeValueAsBytes(envelope))
                        .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                        .setMessageId(messageId.toString())
                        .build());
    }

    private static Map<String, Object> outcome(
            UUID eventId,
            UUID endpointId,
            int generation,
            int attempts,
            Integer httpStatus,
            String errorCode,
            Integer latencyMs) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("eventId", eventId.toString());
        payload.put("endpointId", endpointId.toString());
        payload.put("replayGeneration", generation);
        payload.put("attemptCount", attempts);
        payload.put("lastHttpStatus", httpStatus);
        payload.put("lastErrorCode", errorCode);
        payload.put("lastLatencyMs", latencyMs);
        return payload;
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

    private String bearer(UUID tenantId) {
        return "Bearer " + TestJwts.userToken(KEY_PAIR, tenantId);
    }

    private JsonNode read(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
