package com.webhook.platform.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.security.KeyPair;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.BeforeEach;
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
import org.springframework.http.MediaType;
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
import com.webhook.platform.common.amqp.AmqpNames;
import com.webhook.platform.common.amqp.MessageEnvelope;
import com.webhook.platform.common.web.CorrelationIdConstants;
import com.webhook.platform.event.outbox.OutboxEvent;
import com.webhook.platform.event.outbox.OutboxEventRepository;
import com.webhook.platform.event.outbox.OutboxPoller;
import com.webhook.platform.event.projection.DeliveryRequestId;
import com.webhook.platform.event.projection.DeliveryRequestRepository;
import com.webhook.platform.event.projection.DeliveryStatusProjection;
import com.webhook.platform.event.projection.EndpointStatusProjection;
import com.webhook.platform.event.projection.EndpointStatusProjectionId;
import com.webhook.platform.event.projection.EndpointStatusProjectionRepository;
import com.webhook.platform.event.projection.SubscriptionProjection;
import com.webhook.platform.event.projection.SubscriptionProjectionId;
import com.webhook.platform.event.projection.SubscriptionProjectionRepository;
import com.webhook.platform.event.support.PemTestKeys;
import com.webhook.platform.event.support.TestJwts;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class EventApiIT {

    private static final KeyPair KEY_PAIR = PemTestKeys.generate();

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Container
    @ServiceConnection
    static RabbitMQContainer rabbit = new RabbitMQContainer("rabbitmq:3.13-alpine");

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("event.jwt.public-key", () -> PemTestKeys.publicPem(KEY_PAIR));
    }

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    @Autowired
    OutboxEventRepository outboxEventRepository;

    @Autowired
    OutboxPoller outboxPoller;

    @Autowired
    RabbitTemplate rabbitTemplate;

    @Autowired
    RabbitListenerEndpointRegistry listenerRegistry;

    @Autowired
    EndpointStatusProjectionRepository endpointStatusProjectionRepository;

    @Autowired
    SubscriptionProjectionRepository subscriptionProjectionRepository;

    @Autowired
    DeliveryRequestRepository deliveryRequestRepository;

    @BeforeEach
    void drainOutbox() {
        outboxPoller.publishBatch();
    }

    @Test
    void immediateMatchWritesGenerationZeroAndOneRematch() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID endpointId = UUID.randomUUID();
        String token = bearer(tenantId);
        projectActiveSubscription(tenantId, endpointId, "order.created", 1, 1);

        JsonNode created = read(mockMvc.perform(post("/api/v1/events")
                        .header("Authorization", token)
                        .header("Idempotency-Key", "evt-1")
                        .header(CorrelationIdConstants.HEADER, "corr-ev")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"eventType":"order.created","payload":{"orderId":"9"},"source":"orders"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.eventType").value("order.created"))
                .andReturn());
        UUID eventId = UUID.fromString(created.get("id").asText());

        List<OutboxEvent> outbox = outboxEventRepository.findByTenantIdOrderByIdAsc(tenantId);
        assertThat(outbox.stream().map(OutboxEvent::getRoutingKey).toList())
                .containsExactly(AmqpNames.DELIVERY_REQUESTED, AmqpNames.EVENT_REMATCH_DELAY_QUEUE);
        assertThat(outbox.get(0).getExchange()).isEqualTo(AmqpNames.TOPIC_EXCHANGE);
        JsonNode requested = objectMapper.readTree(outbox.get(0).getEnvelope());
        assertThat(requested.path("payload").path("replayGeneration").asInt()).isZero();
        assertThat(outbox.get(0).getEnvelope())
                .contains(eventId.toString())
                .contains(endpointId.toString())
                .doesNotContain("secret")
                .doesNotContain("https://");
        assertThat(outbox.get(1).getExchange()).isEmpty();
        assertThat(outbox.get(1).getEnvelope()).contains(AmqpNames.EVENT_REMATCH).contains(eventId.toString());

        mockMvc.perform(get("/api/v1/events/" + eventId).header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payload.orderId").value("9"))
                .andExpect(jsonPath("$.deliveries[0].endpointId").value(endpointId.toString()))
                .andExpect(jsonPath("$.deliveries[0].status").value(DeliveryStatusProjection.PENDING))
                .andExpect(jsonPath("$.deliveries[0].replayGeneration").value(0));
    }

    @Test
    void rematchCatchUpQueuesOnlyNewEndpointAndIsIdempotent() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID endpointId = UUID.randomUUID();
        String token = bearer(tenantId);

        JsonNode created = read(mockMvc.perform(post("/api/v1/events")
                        .header("Authorization", token)
                        .header("Idempotency-Key", "late-sub")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventType\":\"order.created\",\"payload\":{\"n\":1}}"))
                .andExpect(status().isCreated())
                .andReturn());
        UUID eventId = UUID.fromString(created.get("id").asText());
        assertThat(outboxEventRepository.findByTenantIdOrderByIdAsc(tenantId))
                .extracting(OutboxEvent::getRoutingKey)
                .containsExactly(AmqpNames.EVENT_REMATCH_DELAY_QUEUE);

        projectActiveSubscription(tenantId, endpointId, "order.created", 1, 1);
        publishEnvelope(
                AmqpNames.EVENT_REMATCH,
                tenantId,
                Map.of("eventId", eventId.toString(), "tenantId", tenantId.toString()));

        await(() -> deliveryRequestRepository.existsById(new DeliveryRequestId(eventId, endpointId, 0)));
        assertThat(outboxEventRepository.findByTenantIdOrderByIdAsc(tenantId).stream()
                        .filter(row -> AmqpNames.DELIVERY_REQUESTED.equals(row.getRoutingKey()))
                        .count())
                .isEqualTo(1);

        publishEnvelope(
                AmqpNames.EVENT_REMATCH,
                tenantId,
                Map.of("eventId", eventId.toString(), "tenantId", tenantId.toString()));
        Thread.sleep(300);
        assertThat(outboxEventRepository.findByTenantIdOrderByIdAsc(tenantId).stream()
                        .filter(row -> AmqpNames.DELIVERY_REQUESTED.equals(row.getRoutingKey()))
                        .count())
                .isEqualTo(1);
    }

    @Test
    void staleProjectionVersionsAreIgnored() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID endpointId = UUID.randomUUID();
        projectActiveSubscription(tenantId, endpointId, "order.created", 5, 4);

        Map<String, Object> staleEndpoint = endpointPayload(tenantId, endpointId, "DISABLED", 2);
        publishEnvelope(AmqpNames.ENDPOINT_UPSERTED, tenantId, staleEndpoint);
        Map<String, Object> staleSub = subscriptionPayload(tenantId, endpointId, "order.created", 1);
        publishEnvelope(AmqpNames.SUBSCRIPTION_DELETED, tenantId, staleSub);
        Thread.sleep(400);

        EndpointStatusProjection endpoint = endpointStatusProjectionRepository
                .findById(new EndpointStatusProjectionId(tenantId, endpointId))
                .orElseThrow();
        assertThat(endpoint.getConfigVersion()).isEqualTo(5);
        assertThat(endpoint.getStatus()).isEqualTo("ACTIVE");
        SubscriptionProjection subscription = subscriptionProjectionRepository
                .findById(new SubscriptionProjectionId(tenantId, endpointId, "order.created"))
                .orElseThrow();
        assertThat(subscription.getSubscriptionVersion()).isEqualTo(4);
        assertThat(subscription.isDeleted()).isFalse();
    }

    @Test
    void tenantIsolationOnGetReplayAndList() throws Exception {
        UUID tenantA = UUID.randomUUID();
        UUID tenantB = UUID.randomUUID();
        UUID endpointA = UUID.randomUUID();
        UUID endpointB = UUID.randomUUID();
        projectActiveSubscription(tenantA, endpointA, "order.created", 1, 1);
        projectActiveSubscription(tenantB, endpointB, "order.created", 1, 1);

        JsonNode created = read(mockMvc.perform(post("/api/v1/events")
                        .header("Authorization", bearer(tenantA))
                        .header("Idempotency-Key", "a-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventType\":\"order.created\",\"payload\":{\"x\":1}}"))
                .andExpect(status().isCreated())
                .andReturn());
        UUID eventId = UUID.fromString(created.get("id").asText());

        mockMvc.perform(get("/api/v1/events/" + eventId).header("Authorization", bearer(tenantB)))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/events/" + eventId + "/replay")
                        .header("Authorization", bearer(tenantB))
                        .header("Idempotency-Key", "b-replay")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"endpointId\":\"" + endpointB + "\"}"))
                .andExpect(status().isNotFound());
        String listB = mockMvc.perform(get("/api/v1/events").header("Authorization", bearer(tenantB)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(listB).doesNotContain(eventId.toString());

        mockMvc.perform(post("/api/v1/events/" + eventId + "/replay")
                        .header("Authorization", bearer(tenantA))
                        .header("Idempotency-Key", "a-replay")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"endpointId\":\"" + endpointB + "\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void duplicateIdempotencyAndReplayDoNotDoubleOutbox() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID endpointId = UUID.randomUUID();
        String token = bearer(tenantId);
        projectActiveSubscription(tenantId, endpointId, "order.created", 1, 1);

        JsonNode first = read(mockMvc.perform(post("/api/v1/events")
                        .header("Authorization", token)
                        .header("Idempotency-Key", "same-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventType\":\"order.created\",\"payload\":{\"a\":1}}"))
                .andExpect(status().isCreated())
                .andReturn());
        UUID eventId = UUID.fromString(first.get("id").asText());
        mockMvc.perform(post("/api/v1/events")
                        .header("Authorization", token)
                        .header("Idempotency-Key", "same-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventType\":\"order.created\",\"payload\":{\"a\":2}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(eventId.toString()));
        assertThat(outboxEventRepository.findByTenantIdOrderByIdAsc(tenantId).stream()
                        .filter(row -> AmqpNames.DELIVERY_REQUESTED.equals(row.getRoutingKey()))
                        .count())
                .isEqualTo(1);

        JsonNode replay = read(mockMvc.perform(post("/api/v1/events/" + eventId + "/replay")
                        .header("Authorization", token)
                        .header("Idempotency-Key", "replay-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"endpointId\":\"" + endpointId + "\"}"))
                .andExpect(status().isAccepted())
                .andReturn());
        mockMvc.perform(post("/api/v1/events/" + eventId + "/replay")
                        .header("Authorization", token)
                        .header("Idempotency-Key", "replay-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"endpointId\":\"" + endpointId + "\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.replayId").value(replay.get("replayId").asText()));
        assertThat(outboxEventRepository.findByTenantIdOrderByIdAsc(tenantId).stream()
                        .filter(row -> AmqpNames.DELIVERY_REPLAY_REQUESTED.equals(row.getRoutingKey()))
                        .count())
                .isEqualTo(1);
        assertThat(outboxEventRepository.findByTenantIdOrderByIdAsc(tenantId).stream()
                        .filter(row -> AmqpNames.DELIVERY_REPLAY_REQUESTED.equals(row.getRoutingKey()))
                        .findFirst())
                .get()
                .extracting(OutboxEvent::getEnvelope)
                .asString()
                .contains("replayId")
                .doesNotContain("replayGeneration");
    }

    @Test
    void disabledEndpointDoesNotMatchAndMissingJwtIsUnauthorized() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID endpointId = UUID.randomUUID();
        publishEnvelope(AmqpNames.ENDPOINT_UPSERTED, tenantId, endpointPayload(tenantId, endpointId, "DISABLED", 1));
        publishEnvelope(
                AmqpNames.SUBSCRIPTION_UPSERTED,
                tenantId,
                subscriptionPayload(tenantId, endpointId, "order.created", 1));
        await(() -> endpointStatusProjectionRepository
                .findById(new EndpointStatusProjectionId(tenantId, endpointId))
                .filter(row -> "DISABLED".equals(row.getStatus()))
                .isPresent());

        mockMvc.perform(post("/api/v1/events")
                        .header("Authorization", bearer(tenantId))
                        .header("Idempotency-Key", "disabled")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventType\":\"order.created\",\"payload\":{}}"))
                .andExpect(status().isCreated());
        assertThat(outboxEventRepository.findByTenantIdOrderByIdAsc(tenantId))
                .extracting(OutboxEvent::getRoutingKey)
                .containsExactly(AmqpNames.EVENT_REMATCH_DELAY_QUEUE);

        mockMvc.perform(post("/api/v1/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventType\":\"order.created\",\"payload\":{}}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/events")
                        .header("Authorization", bearer(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventType\":\"order.created\",\"payload\":{}}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void deliveryStatusProjectionAndListenersNeverBindSecrets() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID endpointId = UUID.randomUUID();
        String token = bearer(tenantId);
        projectActiveSubscription(tenantId, endpointId, "order.created", 1, 1);
        JsonNode created = read(mockMvc.perform(post("/api/v1/events")
                        .header("Authorization", token)
                        .header("Idempotency-Key", "status-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventType\":\"order.created\",\"payload\":{\"ok\":true}}"))
                .andExpect(status().isCreated())
                .andReturn());
        UUID eventId = UUID.fromString(created.get("id").asText());

        Map<String, Object> outcome = new LinkedHashMap<>();
        outcome.put("eventId", eventId.toString());
        outcome.put("endpointId", endpointId.toString());
        outcome.put("replayGeneration", 0);
        outcome.put("attemptCount", 1);
        outcome.put("lastHttpStatus", 200);
        publishEnvelope(AmqpNames.DELIVERY_SUCCEEDED, tenantId, outcome);
        await(() -> {
            try {
                JsonNode detail = objectMapper.readTree(mockMvc.perform(
                                get("/api/v1/events/" + eventId).header("Authorization", token))
                        .andReturn()
                        .getResponse()
                        .getContentAsString());
                return "SUCCESS".equals(detail.at("/deliveries/0/status").asText());
            } catch (Exception ex) {
                return false;
            }
        });

        for (var container : listenerRegistry.getListenerContainers()) {
            if (container instanceof AbstractMessageListenerContainer amlc) {
                assertThat(amlc.getQueueNames())
                        .doesNotContain(AmqpNames.SECRETS_EXCHANGE)
                        .doesNotContain("webhook.secrets")
                        .doesNotContain("delivery.q.secrets");
            }
        }
    }

    private void projectActiveSubscription(
            UUID tenantId, UUID endpointId, String eventType, long configVersion, long subscriptionVersion)
            throws Exception {
        publishEnvelope(
                AmqpNames.ENDPOINT_UPSERTED,
                tenantId,
                endpointPayload(tenantId, endpointId, "ACTIVE", configVersion));
        publishEnvelope(
                AmqpNames.SUBSCRIPTION_UPSERTED,
                tenantId,
                subscriptionPayload(tenantId, endpointId, eventType, subscriptionVersion));
        await(() -> endpointStatusProjectionRepository
                        .findById(new EndpointStatusProjectionId(tenantId, endpointId))
                        .filter(row -> row.getConfigVersion() == configVersion)
                        .isPresent()
                && subscriptionProjectionRepository
                        .findById(new SubscriptionProjectionId(tenantId, endpointId, eventType))
                        .filter(row -> row.getSubscriptionVersion() == subscriptionVersion && !row.isDeleted())
                        .isPresent());
    }

    private void publishEnvelope(String routingKey, UUID tenantId, Map<String, Object> payload) throws Exception {
        UUID messageId = UUID.randomUUID();
        MessageEnvelope envelope = new MessageEnvelope(messageId, tenantId, routingKey, Instant.now(), payload);
        rabbitTemplate.send(
                AmqpNames.TOPIC_EXCHANGE,
                routingKey,
                MessageBuilder.withBody(objectMapper.writeValueAsBytes(envelope))
                        .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                        .setMessageId(messageId.toString())
                        .build());
    }

    private static Map<String, Object> endpointPayload(UUID tenantId, UUID endpointId, String status, long version) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("endpointId", endpointId.toString());
        payload.put("tenantId", tenantId.toString());
        payload.put("url", "https://hooks.example.test/orders");
        payload.put("description", "orders");
        payload.put("status", status);
        payload.put("timeoutMs", 10000);
        payload.put("maxRetries", 5);
        payload.put("configVersion", version);
        return payload;
    }

    private static Map<String, Object> subscriptionPayload(
            UUID tenantId, UUID endpointId, String eventType, long version) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("endpointId", endpointId.toString());
        payload.put("tenantId", tenantId.toString());
        payload.put("eventType", eventType);
        payload.put("subscriptionVersion", version);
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
