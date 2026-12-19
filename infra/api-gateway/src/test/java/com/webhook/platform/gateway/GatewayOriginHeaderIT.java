package com.webhook.platform.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.security.KeyPair;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.webhook.platform.gateway.support.PemTestKeys;
import com.webhook.platform.gateway.support.StubBackend;
import com.webhook.platform.gateway.support.TestJwts;
import com.webhook.platform.gateway.web.GatewayHeaders;

/**
 * Runs the Gateway with the real {@code render} profile (the test profile only points the routes
 * at a local stub) and checks that every routed request carries exactly the configured
 * X-Gateway-Origin value, whatever the client sent.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles({"render", "test"})
@Testcontainers(disabledWithoutDocker = true)
class GatewayOriginHeaderIT {

    private static final String ORIGIN_SECRET = "it-gateway-origin-secret-3f9a";
    private static final String INTERNAL_SECRET = "test-internal-secret";
    private static final KeyPair KEY_PAIR = PemTestKeys.generate();
    private static final StubBackend STUB = new StubBackend();

    @Container
    @ServiceConnection(name = "redis")
    static GenericContainer<?> redis = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("gateway.jwt.public-key", () -> PemTestKeys.publicPem(KEY_PAIR));
        registry.add("gateway.api-key.pepper", () -> "origin-it-pepper");
        registry.add("gateway.internal-gateway-secret", () -> INTERNAL_SECRET);
        registry.add("GATEWAY_TEST_UPSTREAM", STUB::baseUri);
        registry.add("GATEWAY_ORIGIN_SECRET", () -> ORIGIN_SECRET);
        registry.add("FRONTEND_ORIGIN", () -> "https://demo.example.test");
        registry.add("AUTH_SERVICE_URL", STUB::baseUri);
        registry.add("WEBHOOK_SERVICE_URL", STUB::baseUri);
        registry.add("EVENT_SERVICE_URL", STUB::baseUri);
        registry.add("ANALYTICS_SERVICE_URL", STUB::baseUri);
        registry.add("DELIVERY_SERVICE_URL", STUB::baseUri);
        registry.add("NOTIFICATION_SERVICE_URL", STUB::baseUri);
    }

    @AfterAll
    static void stopStub() {
        STUB.close();
    }

    @LocalServerPort
    int port;

    private WebTestClient client;

    @BeforeEach
    void setUp() {
        client = WebTestClient.bindToServer()
                .baseUrl("http://127.0.0.1:" + port)
                .responseTimeout(Duration.ofSeconds(15))
                .build();
        STUB.reset();
    }

    @Test
    void routedRequestCarriesTheConfiguredOriginHeader() {
        client.get().uri("/api/v1/jwks").exchange().expectStatus().isOk();

        assertThat(STUB.lastDownstream().gatewayOrigin()).containsExactly(ORIGIN_SECRET);
    }

    @Test
    void forgedClientHeaderIsOverwrittenNotAppended() {
        String token = TestJwts.userToken(KEY_PAIR, UUID.randomUUID(), Instant.now().plusSeconds(300));

        client.get()
                .uri("/api/v1/endpoints/demo")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header(StubBackend.GATEWAY_ORIGIN, "forged-by-client")
                .header(StubBackend.GATEWAY_ORIGIN, "second-forged-value")
                .exchange()
                .expectStatus()
                .isOk();

        assertThat(STUB.lastDownstream().gatewayOrigin()).containsExactly(ORIGIN_SECRET);
        // Existing protections still apply under the render profile.
        assertThat(STUB.lastDownstream().authorization()).isEqualTo("Bearer " + token);
        assertThat(STUB.lastDownstream().internalSecret()).isNull();
    }

    @Test
    void jwtVerificationStillRunsBeforeForwarding() {
        client.get()
                .uri("/api/v1/events")
                .header(StubBackend.GATEWAY_ORIGIN, ORIGIN_SECRET)
                .exchange()
                .expectStatus()
                .isUnauthorized();

        assertThat(STUB.downstream()).isEmpty();
    }

    @Test
    void clientInternalSecretIsStillStrippedUnderRenderProfile() {
        client.get()
                .uri("/api/v1/jwks")
                .header(GatewayHeaders.INTERNAL_GATEWAY_SECRET, "client-guess")
                .exchange()
                .expectStatus()
                .isOk();

        assertThat(STUB.lastDownstream().internalSecret()).isNull();
        assertThat(STUB.lastDownstream().gatewayOrigin()).containsExactly(ORIGIN_SECRET);
    }

    @Test
    void gatewayRouteTableIsNotExposed() {
        client.get().uri("/actuator/gateway/routes").exchange().expectStatus().isNotFound();
    }

    @Test
    void wakeRoutesReachOnlyTheConsumersHealthEndpoint() {
        for (String service : new String[] {"delivery", "notification"}) {
            client.get()
                    .uri("/health/" + service)
                    .exchange()
                    .expectStatus()
                    .isOk()
                    .expectBody()
                    .json("{\"status\":\"UP\"}");
        }
        // Nothing reached the stub's API handler: only /actuator/health was called.
        assertThat(STUB.downstream()).isEmpty();
    }

    @Test
    void wakeRoutesMatchOnlyTheExactPathAndReadMethods() {
        client.post().uri("/health/delivery").exchange().expectStatus().isNotFound();
        client.delete().uri("/health/notification").exchange().expectStatus().isNotFound();
        client.get().uri("/health/delivery/anything").exchange().expectStatus().isNotFound();
        client.get().uri("/health/notification/api/v1/x").exchange().expectStatus().isNotFound();
        assertThat(STUB.downstream()).isEmpty();
    }
}
