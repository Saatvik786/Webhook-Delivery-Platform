package com.webhook.platform.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.security.KeyPair;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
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
import com.webhook.platform.auth.apikey.ApiKeyHasher;
import com.webhook.platform.auth.outbox.OutboxEvent;
import com.webhook.platform.auth.outbox.OutboxEventRepository;
import com.webhook.platform.auth.outbox.OutboxPoller;
import com.webhook.platform.auth.support.PemTestKeys;
import com.webhook.platform.auth.user.UserRepository;
import com.webhook.platform.common.amqp.AmqpNames;
import com.webhook.platform.common.web.CorrelationIdConstants;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class AuthApiIT {

    private static final KeyPair KEY_PAIR = PemTestKeys.generate();

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Container
    @ServiceConnection
    static RabbitMQContainer rabbit = new RabbitMQContainer("rabbitmq:3.13-alpine");

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("auth.jwt.private-key", () -> PemTestKeys.privatePem(KEY_PAIR));
        registry.add("auth.jwt.public-key", () -> PemTestKeys.publicPem(KEY_PAIR));
        registry.add("auth.api-key.pepper", () -> "integration-test-pepper");
        registry.add("auth.internal-gateway-secret", () -> "test-internal-secret");
        registry.add("eureka.client.enabled", () -> "false");
        registry.add("eureka.client.register-with-eureka", () -> "false");
        registry.add("eureka.client.fetch-registry", () -> "false");
        registry.add("auth.outbox.poller-enabled", () -> "false");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ApiKeyHasher apiKeyHasher;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @Autowired
    private OutboxPoller outboxPoller;

    @Autowired
    private RabbitAdmin rabbitAdmin;

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Test
    void registerLoginMeAndRefresh() throws Exception {
        String slug = "acme-" + UUID.randomUUID().toString().substring(0, 8);
        JsonNode tokens = register(slug, "admin@acme.test");
        String access = tokens.get("accessToken").asText();
        String refresh = tokens.get("refreshToken").asText();

        mockMvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(header().exists(CorrelationIdConstants.HEADER))
                .andExpect(jsonPath("$.email").value("admin@acme.test"))
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.tenantSlug").value(slug));

        JsonNode refreshed = read(mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh + "\"}"))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(refreshed.get("accessToken").asText()).isNotBlank();

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void duplicateSlugConflicts() throws Exception {
        String slug = "dup-" + UUID.randomUUID().toString().substring(0, 8);
        register(slug, "one@example.test");
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerJson(slug, "two@example.test")))
                .andExpect(status().isConflict());
    }

    @Test
    void apiKeyCreateResolveRevokeAndInternalSecret() throws Exception {
        String slug = "keys-" + UUID.randomUUID().toString().substring(0, 8);
        String access = register(slug, "admin@keys.test").get("accessToken").asText();

        JsonNode created = read(mockMvc.perform(post("/api/v1/api-keys")
                        .header("Authorization", "Bearer " + access)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"ingest\",\"scopes\":\"events:write\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.key").isString())
                .andReturn());
        String rawKey = created.get("key").asText();
        assertThat(rawKey).startsWith("whk_live_");

        mockMvc.perform(get("/api/v1/api-keys").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].key").doesNotExist());

        mockMvc.perform(post("/internal/api-keys/resolve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keyHash\":\"" + apiKeyHasher.hash(rawKey) + "\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/internal/api-keys/resolve")
                        .header("X-Internal-Gateway-Secret", "test-internal-secret")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keyHash\":\"" + apiKeyHasher.hash(rawKey) + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isString())
                .andExpect(jsonPath("$.expiresIn").value(60));

        UUID keyId = UUID.fromString(created.get("id").asText());
        mockMvc.perform(delete("/api/v1/api-keys/" + keyId).header("Authorization", "Bearer " + access))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/internal/api-keys/resolve")
                        .header("X-Internal-Gateway-Secret", "test-internal-secret")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keyHash\":\"" + apiKeyHasher.hash(rawKey) + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tenantIsolationOnApiKeysAndUsers() throws Exception {
        String slugA = "ten-a-" + UUID.randomUUID().toString().substring(0, 8);
        String slugB = "ten-b-" + UUID.randomUUID().toString().substring(0, 8);
        JsonNode tokensA = register(slugA, "a@example.test");
        JsonNode tokensB = register(slugB, "b@example.test");
        String accessA = tokensA.get("accessToken").asText();
        String accessB = tokensB.get("accessToken").asText();

        JsonNode created = read(mockMvc.perform(post("/api/v1/api-keys")
                        .header("Authorization", "Bearer " + accessA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"a-key\"}"))
                .andExpect(status().isCreated())
                .andReturn());
        UUID keyId = UUID.fromString(created.get("id").asText());

        String listB = mockMvc.perform(get("/api/v1/api-keys").header("Authorization", "Bearer " + accessB))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(listB).doesNotContain(keyId.toString());

        mockMvc.perform(delete("/api/v1/api-keys/" + keyId).header("Authorization", "Bearer " + accessB))
                .andExpect(status().isNotFound());

        JsonNode meA = read(mockMvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + accessA))
                .andExpect(status().isOk())
                .andReturn());
        UUID userA = UUID.fromString(meA.get("userId").asText());
        UUID tenantB = UUID.fromString(read(mockMvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + accessB))
                        .andExpect(status().isOk())
                        .andReturn())
                .get("tenantId")
                .asText());

        assertThat(userRepository.findByIdAndTenantId(userA, tenantB)).isEmpty();
        assertThat(userRepository.findByIdAndTenantId(userA, UUID.fromString(meA.get("tenantId").asText())))
                .isPresent();
    }

    @Test
    void registerWritesAndPublishesTenantCreated() throws Exception {
        outboxPoller.publishBatch();
        Queue queue = rabbitAdmin.declareQueue();
        rabbitAdmin.declareBinding(BindingBuilder.bind(queue)
                .to(new TopicExchange(AmqpNames.TOPIC_EXCHANGE, true, false))
                .with(AmqpNames.TENANT_CREATED));

        String slug = "created-" + UUID.randomUUID().toString().substring(0, 8);
        String contact = "ops@" + slug + ".test";
        JsonNode tokens = register(slug, contact);
        UUID tenantId = UUID.fromString(read(mockMvc.perform(get("/api/v1/me")
                        .header("Authorization", "Bearer " + tokens.get("accessToken").asText()))
                .andExpect(status().isOk())
                .andReturn())
                .get("tenantId")
                .asText());

        assertThat(outboxEventRepository.findByTenantIdOrderByIdAsc(tenantId))
                .extracting(OutboxEvent::getRoutingKey)
                .containsExactly(AmqpNames.TENANT_CREATED);
        assertThat(outboxEventRepository.findByTenantIdOrderByIdAsc(tenantId).getFirst().getEnvelope())
                .contains(contact)
                .contains(slug)
                .doesNotContain("password1");

        outboxPoller.publishBatch();
        org.springframework.amqp.core.Message message = rabbitTemplate.receive(queue.getName(), 5000);
        assertThat(message).isNotNull();
        JsonNode envelope = objectMapper.readTree(message.getBody());
        assertThat(envelope.path("type").asText()).isEqualTo(AmqpNames.TENANT_CREATED);
        assertThat(envelope.path("payload").path("email").asText()).isEqualTo(contact);
        assertThat(envelope.path("payload").path("tenantSlug").asText()).isEqualTo(slug);
        assertThat(envelope.toString()).doesNotContain("password1");
    }

    @Test
    void loginRejectsBadPassword() throws Exception {
        String slug = "bad-" + UUID.randomUUID().toString().substring(0, 8);
        register(slug, "admin@bad.test");
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tenantSlug":"%s","email":"admin@bad.test","password":"wrong-password"}
                                """.formatted(slug)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void jwksExposesPublicKeyOnly() throws Exception {
        mockMvc.perform(get("/api/v1/jwks"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keys[0].kty").value("RSA"))
                .andExpect(jsonPath("$.keys[0].d").doesNotExist());
    }

    private JsonNode register(String slug, String email) throws Exception {
        return read(mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerJson(slug, email)))
                .andExpect(status().isCreated())
                .andReturn());
    }

    private static String registerJson(String slug, String email) {
        return """
                {"tenantName":"Tenant %s","tenantSlug":"%s","email":"%s","password":"password1"}
                """.formatted(slug, slug, email);
    }

    private JsonNode read(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
