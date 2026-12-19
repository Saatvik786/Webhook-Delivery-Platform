package com.webhook.platform.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.security.KeyPair;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.webhook.platform.common.security.PeppedHmacSha256;
import com.webhook.platform.common.web.CorrelationIdConstants;
import com.webhook.platform.gateway.support.PemTestKeys;
import com.webhook.platform.gateway.support.StubBackend;
import com.webhook.platform.gateway.support.TestJwts;
import com.webhook.platform.gateway.web.GatewayHeaders;

import reactor.core.publisher.Mono;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class GatewayAuthIT {

    private static final KeyPair KEY_PAIR = PemTestKeys.generate();
    private static final String PEPPER = "integration-test-pepper";
    private static final String RAW_API_KEY = "whk_live_gateway_it_key";
    private static final StubBackend STUB = new StubBackend();

    @Container
    @ServiceConnection(name = "redis")
    static GenericContainer<?> redis = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("gateway.jwt.public-key", () -> PemTestKeys.publicPem(KEY_PAIR));
        registry.add("gateway.api-key.pepper", () -> PEPPER);
        registry.add("gateway.internal-gateway-secret", () -> "test-internal-secret");
        registry.add("GATEWAY_TEST_UPSTREAM", STUB::baseUri);
    }

    @AfterAll
    static void stopStub() {
        STUB.close();
    }

    @LocalServerPort
    int port;

    @Autowired
    ReactiveStringRedisTemplate redisTemplate;

    private WebTestClient client;

    @BeforeEach
    void setUp() {
        client = WebTestClient.bindToServer()
                .baseUrl("http://127.0.0.1:" + port)
                .responseTimeout(Duration.ofSeconds(15))
                .build();
        STUB.reset();
        STUB.setExpectedHash(PeppedHmacSha256.hex(PEPPER, RAW_API_KEY));
        redisTemplate
                .keys("gateway:*")
                .collectList()
                .flatMap(keys -> keys.isEmpty() ? Mono.empty() : redisTemplate.delete(keys.toArray(String[]::new)))
                .block();
    }

    @Test
    void validJwtIsForwardedAndSpoofedTenantHeaderIsStripped() {
        UUID tenantId = UUID.randomUUID();
        String token = TestJwts.userToken(KEY_PAIR, tenantId, Instant.now().plusSeconds(300));

        client.get()
                .uri("/api/v1/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header(GatewayHeaders.TENANT_ID, UUID.randomUUID().toString())
                .header(CorrelationIdConstants.HEADER, "corr-jwt")
                .exchange()
                .expectStatus()
                .isOk()
                .expectHeader()
                .valueEquals(CorrelationIdConstants.HEADER, "corr-jwt");

        assertThat(STUB.lastDownstream().authorization()).isEqualTo("Bearer " + token);
        assertThat(STUB.lastDownstream().tenantId()).isNull();
        assertThat(STUB.lastDownstream().internalSecret()).isNull();
        // Without the render profile the Gateway adds no origin header (local Compose behaviour).
        assertThat(STUB.lastDownstream().gatewayOrigin()).isNull();
    }

    @Test
    void missingAndInvalidJwtAreRejected() {
        client.get().uri("/api/v1/me").exchange().expectStatus().isUnauthorized();

        client.get()
                .uri("/api/v1/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer not-a-jwt")
                .exchange()
                .expectStatus()
                .isUnauthorized()
                .expectHeader()
                .contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);

        String expired = TestJwts.userToken(KEY_PAIR, UUID.randomUUID(), Instant.now().minusSeconds(30));
        client.get()
                .uri("/api/v1/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + expired)
                .exchange()
                .expectStatus()
                .isUnauthorized();

        KeyPair other = PemTestKeys.generate();
        String wrongKey = TestJwts.userToken(other, UUID.randomUUID(), Instant.now().plusSeconds(300));
        client.get()
                .uri("/api/v1/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + wrongKey)
                .exchange()
                .expectStatus()
                .isUnauthorized();
    }

    @Test
    void apiKeyCacheMissHitsAuthThenCacheHitSkipsAuthAndForwardsJwt() {
        UUID tenantId = UUID.randomUUID();
        String issued = TestJwts.apiKeyToken(KEY_PAIR, tenantId, Instant.now().plusSeconds(60));
        STUB.setResolveToken(issued);
        STUB.setResolveRateLimit(60);

        client.get()
                .uri("/api/v1/endpoints/demo")
                .header(GatewayHeaders.API_KEY, RAW_API_KEY)
                .exchange()
                .expectStatus()
                .isOk();
        assertThat(STUB.resolveCalls()).isEqualTo(1);
        assertThat(STUB.lastDownstream().authorization()).isEqualTo("Bearer " + issued);
        assertThat(STUB.lastDownstream().apiKey()).isNull();
        assertThat(STUB.lastDownstream().tenantId()).isNull();

        client.get()
                .uri("/api/v1/endpoints/demo")
                .header(GatewayHeaders.API_KEY, RAW_API_KEY)
                .exchange()
                .expectStatus()
                .isOk();
        assertThat(STUB.resolveCalls()).isEqualTo(1);
        assertThat(STUB.downstream()).hasSize(2);
    }

    @Test
    void apiKeyHmacMismatchIsRejectedWithoutForwarding() {
        STUB.setResolveToken(TestJwts.apiKeyToken(KEY_PAIR, UUID.randomUUID(), Instant.now().plusSeconds(60)));

        client.get()
                .uri("/api/v1/endpoints/demo")
                .header(GatewayHeaders.API_KEY, "whk_live_wrong_key")
                .exchange()
                .expectStatus()
                .isUnauthorized();

        assertThat(STUB.resolveCalls()).isEqualTo(1);
        assertThat(STUB.downstream()).isEmpty();
    }

    @Test
    void tenantRateLimitReturns429() {
        UUID tenantId = UUID.randomUUID();
        String token = TestJwts.userToken(KEY_PAIR, tenantId, Instant.now().plusSeconds(300));

        client.get().uri("/api/v1/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange().expectStatus().isOk();
        client.get().uri("/api/v1/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange().expectStatus().isOk();
        client.get()
                .uri("/api/v1/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus()
                .isEqualTo(429)
                .expectHeader()
                .exists("Retry-After");
    }

    @Test
    void apiKeyRateLimitUsesResolvedQuota() {
        UUID tenantId = UUID.randomUUID();
        STUB.setResolveToken(TestJwts.apiKeyToken(KEY_PAIR, tenantId, Instant.now().plusSeconds(60)));
        STUB.setResolveRateLimit(2);

        client.get().uri("/api/v1/endpoints/demo").header(GatewayHeaders.API_KEY, RAW_API_KEY).exchange().expectStatus().isOk();
        client.get().uri("/api/v1/endpoints/demo").header(GatewayHeaders.API_KEY, RAW_API_KEY).exchange().expectStatus().isOk();
        client.get()
                .uri("/api/v1/endpoints/demo")
                .header(GatewayHeaders.API_KEY, RAW_API_KEY)
                .exchange()
                .expectStatus()
                .isEqualTo(429);
    }

    @Test
    void loginIpRateLimitReturns429() {
        client.post()
                .uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"tenantSlug\":\"acme\",\"email\":\"a@b.c\",\"password\":\"password1\"}")
                .exchange()
                .expectStatus()
                .isOk();
        client.post()
                .uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"tenantSlug\":\"acme\",\"email\":\"a@b.c\",\"password\":\"password1\"}")
                .exchange()
                .expectStatus()
                .isOk();
        client.post()
                .uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"tenantSlug\":\"acme\",\"email\":\"a@b.c\",\"password\":\"password1\"}")
                .exchange()
                .expectStatus()
                .isEqualTo(429);
    }

    @Test
    void securityBoundaries() {
        String token = TestJwts.userToken(KEY_PAIR, UUID.randomUUID(), Instant.now().plusSeconds(300));

        client.get().uri("/internal/api-keys/resolve").exchange().expectStatus().isNotFound();
        client.get().uri("/api/v1/deliveries").exchange().expectStatus().isNotFound();
        client.get().uri("/api/v1/notifications").exchange().expectStatus().isNotFound();

        client.get()
                .uri("/api/v1/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header(GatewayHeaders.API_KEY, RAW_API_KEY)
                .exchange()
                .expectStatus()
                .isBadRequest();

        client.post()
                .uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{}")
                .exchange()
                .expectStatus()
                .isOk();

        client.get().uri("/health/auth").exchange().expectStatus().isOk();
        // The Delivery/Notification wake routes exist only in the render profile.
        client.get().uri("/health/delivery").exchange().expectStatus().isNotFound();
        client.get().uri("/health/notification").exchange().expectStatus().isNotFound();
    }
}
