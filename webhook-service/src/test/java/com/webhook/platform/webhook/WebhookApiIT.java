package com.webhook.platform.webhook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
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
import com.webhook.platform.common.web.CorrelationIdConstants;
import com.webhook.platform.webhook.outbox.OutboxEvent;
import com.webhook.platform.webhook.outbox.OutboxEventRepository;
import com.webhook.platform.webhook.outbox.OutboxPoller;
import com.webhook.platform.webhook.support.PemTestKeys;
import com.webhook.platform.webhook.support.TestJwts;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class WebhookApiIT {

    private static final KeyPair KEY_PAIR = PemTestKeys.generate();
    private static final String KEK = "0123456789abcdef0123456789abcdef";

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Container
    @ServiceConnection
    static RabbitMQContainer rabbit = new RabbitMQContainer("rabbitmq:3.13-alpine");

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("webhook.jwt.public-key", () -> PemTestKeys.publicPem(KEY_PAIR));
        registry.add("webhook.secret.kek", () -> KEK);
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
    RabbitAdmin rabbitAdmin;

    @Autowired
    RabbitTemplate rabbitTemplate;

    private String topicQueue;
    private String secretsQueue;

    @BeforeEach
    void bindCaptureQueues() {
        outboxPoller.publishBatch();
        topicQueue = "it.topic." + UUID.randomUUID();
        secretsQueue = "it.secrets." + UUID.randomUUID();
        rabbitAdmin.declareQueue(new Queue(topicQueue, false, true, true));
        rabbitAdmin.declareQueue(new Queue(secretsQueue, false, true, true));
        rabbitAdmin.declareBinding(BindingBuilder.bind(new Queue(topicQueue, false, true, true))
                .to(new TopicExchange(AmqpNames.TOPIC_EXCHANGE))
                .with("#"));
        rabbitAdmin.declareBinding(BindingBuilder.bind(new Queue(secretsQueue, false, true, true))
                .to(new TopicExchange(AmqpNames.SECRETS_EXCHANGE))
                .with(AmqpNames.ENDPOINT_SECRET_PROJECTED));
    }

    @Test
    void createReturnsSecretOnceThenHidesItAndWritesOrderedOutbox() throws Exception {
        UUID tenantId = UUID.randomUUID();
        String token = bearer(tenantId);

        JsonNode created = read(mockMvc.perform(post("/api/v1/endpoints")
                        .header("Authorization", token)
                        .header(CorrelationIdConstants.HEADER, "corr-wh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"url":"https://hooks.example.test/orders","description":"orders","eventTypes":["order.created"]}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.signingSecret").isString())
                .andExpect(jsonPath("$.configVersion").value(1))
                .andExpect(jsonPath("$.secretVersion").value(1))
                .andExpect(jsonPath("$.subscriptionVersion").value(1))
                .andReturn());
        String secret = created.get("signingSecret").asText();
        assertThat(secret).startsWith("whsec_");
        UUID id = UUID.fromString(created.get("id").asText());

        mockMvc.perform(get("/api/v1/endpoints/" + id).header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.signingSecret").doesNotExist())
                .andExpect(jsonPath("$.url").value("https://hooks.example.test/orders"));

        List<OutboxEvent> outbox = outboxEventRepository.findByTenantIdOrderByIdAsc(tenantId);
        assertThat(outbox).hasSize(3);
        assertThat(outbox.get(0).getRoutingKey()).isEqualTo(AmqpNames.ENDPOINT_UPSERTED);
        assertThat(outbox.get(0).getExchange()).isEqualTo(AmqpNames.TOPIC_EXCHANGE);
        assertThat(outbox.get(0).getEnvelope()).doesNotContain("secretCiphertext").doesNotContain(secret);
        assertThat(outbox.get(1).getRoutingKey()).isEqualTo(AmqpNames.ENDPOINT_SECRET_PROJECTED);
        assertThat(outbox.get(1).getExchange()).isEqualTo(AmqpNames.SECRETS_EXCHANGE);
        assertThat(outbox.get(1).getEnvelope()).contains("secretCiphertext").doesNotContain(secret);
        assertThat(outbox.get(2).getRoutingKey()).isEqualTo(AmqpNames.SUBSCRIPTION_UPSERTED);

        int published = outboxPoller.publishBatch();
        assertThat(published).isEqualTo(3);
        String topicBody = receive(topicQueue);
        String secretBody = receive(secretsQueue);
        assertThat(topicBody).contains("endpoint.upserted").doesNotContain(secret).doesNotContain("secretCiphertext");
        assertThat(secretBody).contains("endpoint.secret.projected").contains("secretCiphertext").doesNotContain(secret);
    }

    @Test
    void tenantIsolationOnEndpoints() throws Exception {
        UUID tenantA = UUID.randomUUID();
        UUID tenantB = UUID.randomUUID();
        JsonNode created = read(mockMvc.perform(post("/api/v1/endpoints")
                        .header("Authorization", bearer(tenantA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://a.example.test/hook\"}"))
                .andExpect(status().isCreated())
                .andReturn());
        UUID id = UUID.fromString(created.get("id").asText());

        mockMvc.perform(get("/api/v1/endpoints/" + id).header("Authorization", bearer(tenantB)))
                .andExpect(status().isNotFound());
        mockMvc.perform(put("/api/v1/endpoints/" + id)
                        .header("Authorization", bearer(tenantB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://b.example.test/hook\",\"status\":\"ACTIVE\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/endpoints/" + id).header("Authorization", bearer(tenantB)))
                .andExpect(status().isNotFound());
        String listB = mockMvc.perform(get("/api/v1/endpoints").header("Authorization", bearer(tenantB)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(listB).doesNotContain(id.toString());
    }

    @Test
    void rotateUpdateDeleteAndSubscriptions() throws Exception {
        UUID tenantId = UUID.randomUUID();
        String token = bearer(tenantId);
        JsonNode created = read(mockMvc.perform(post("/api/v1/endpoints")
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://hooks.example.test/a\"}"))
                .andExpect(status().isCreated())
                .andReturn());
        UUID id = UUID.fromString(created.get("id").asText());
        String originalSecret = created.get("signingSecret").asText();

        JsonNode rotated = read(mockMvc.perform(post("/api/v1/endpoints/" + id + "/rotate-secret")
                        .header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.secretVersion").value(2))
                .andReturn());
        assertThat(rotated.get("signingSecret").asText()).isNotEqualTo(originalSecret).startsWith("whsec_");

        mockMvc.perform(put("/api/v1/endpoints/" + id)
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://hooks.example.test/b\",\"status\":\"DISABLED\",\"timeoutMs\":2000,\"maxRetries\":3}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configVersion").value(2))
                .andExpect(jsonPath("$.status").value("DISABLED"))
                .andExpect(jsonPath("$.signingSecret").doesNotExist());

        mockMvc.perform(put("/api/v1/endpoints/" + id + "/subscriptions")
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventTypes\":[\"order.created\",\"order.updated\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subscriptionVersion").value(1))
                .andExpect(jsonPath("$.eventTypes[0]").value("order.created"));

        mockMvc.perform(put("/api/v1/endpoints/" + id + "/subscriptions")
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventTypes\":[\"order.created\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subscriptionVersion").value(2))
                .andExpect(jsonPath("$.eventTypes.length()").value(1));

        mockMvc.perform(delete("/api/v1/endpoints/" + id).header("Authorization", token))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/endpoints/" + id).header("Authorization", token))
                .andExpect(status().isNotFound());

        List<OutboxEvent> outbox = outboxEventRepository.findByTenantIdOrderByIdAsc(tenantId);
        assertThat(outbox.stream().map(OutboxEvent::getRoutingKey).toList())
                .contains(AmqpNames.ENDPOINT_UPSERTED, AmqpNames.ENDPOINT_SECRET_PROJECTED, AmqpNames.SUBSCRIPTION_UPSERTED,
                        AmqpNames.SUBSCRIPTION_DELETED, AmqpNames.ENDPOINT_DELETED);
        assertThat(outbox.stream()
                        .filter(event -> AmqpNames.ENDPOINT_DELETED.equals(event.getRoutingKey()))
                        .findFirst())
                .get()
                .extracting(OutboxEvent::getEnvelope)
                .asString()
                .contains("DELETED")
                .doesNotContain("secretCiphertext");
    }

    @Test
    void rejectsHttpUrlAndMissingJwt() throws Exception {
        mockMvc.perform(post("/api/v1/endpoints")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://hooks.example.test/a\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/endpoints")
                        .header("Authorization", bearer(UUID.randomUUID()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"http://hooks.example.test/a\"}"))
                .andExpect(status().isBadRequest());
    }

    private String receive(String queue) {
        var message = rabbitTemplate.receive(queue, 3000);
        assertThat(message).isNotNull();
        return new String(message.getBody(), StandardCharsets.UTF_8);
    }

    private String bearer(UUID tenantId) {
        return "Bearer " + TestJwts.userToken(KEY_PAIR, tenantId);
    }

    private JsonNode read(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
