package com.webhook.platform.notification;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.icegreen.greenmail.util.GreenMail;
import com.icegreen.greenmail.util.ServerSetup;
import com.webhook.platform.common.amqp.AmqpNames;
import com.webhook.platform.common.amqp.MessageEnvelope;
import com.webhook.platform.notification.contact.TenantContactRepository;
import com.webhook.platform.notification.log.NotificationLog;
import com.webhook.platform.notification.log.NotificationLogRepository;
import com.webhook.platform.notification.log.NotificationStatus;

import jakarta.mail.internet.MimeMessage;

@SpringBootTest
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class NotificationAlertIT {

    private static final GreenMail greenMail = startMail();

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Container
    @ServiceConnection
    static RabbitMQContainer rabbit = new RabbitMQContainer("rabbitmq:3.13-alpine");

    private static GreenMail startMail() {
        GreenMail mail = new GreenMail(new ServerSetup(0, "127.0.0.1", ServerSetup.PROTOCOL_SMTP));
        mail.start();
        return mail;
    }

    @AfterAll
    static void stopMail() {
        greenMail.stop();
    }

    @DynamicPropertySource
    static void mailPort(DynamicPropertyRegistry registry) {
        registry.add("spring.mail.port", () -> greenMail.getSmtp().getPort());
        registry.add("spring.mail.host", () -> "127.0.0.1");
    }

    @Autowired
    ObjectMapper objectMapper;

    @Autowired
    RabbitTemplate rabbitTemplate;

    @Autowired
    TenantContactRepository tenantContactRepository;

    @Autowired
    NotificationLogRepository notificationLogRepository;

    @AfterEach
    void purgeMail() throws Exception {
        greenMail.purgeEmailFromAllMailboxes();
    }

    @Test
    void tenantCreatedThenExhaustedSendsRedactedEmailOnce() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        UUID endpointId = UUID.randomUUID();
        publish(AmqpNames.TENANT_CREATED, tenantId, tenantPayload(tenantId, "ops@acme.test", "Acme"));
        await(() -> tenantContactRepository.findByTenantId(tenantId).isPresent());

        Map<String, Object> exhausted = exhaustedPayload(eventId, endpointId, 0, 5, 500, "TIMEOUT");
        exhausted.put("payload", Map.of("orderId", "should-not-appear"));
        publish(AmqpNames.DELIVERY_EXHAUSTED, tenantId, exhausted);

        await(() -> notificationLogRepository
                .findByTenantIdAndEventIdAndEndpointIdAndReplayGeneration(tenantId, eventId, endpointId, 0)
                .filter(row -> row.getStatus() == NotificationStatus.SENT)
                .isPresent());
        greenMail.waitForIncomingEmail(5000, 1);
        MimeMessage[] messages = greenMail.getReceivedMessages();
        assertThat(messages).hasSize(1);
        assertThat(messages[0].getAllRecipients()[0].toString()).contains("ops@acme.test");
        assertThat(messages[0].getSubject()).isEqualTo("Webhook delivery exhausted");
        String body = messages[0].getContent().toString();
        assertThat(body)
                .contains(eventId.toString())
                .contains("TIMEOUT")
                .contains("replayGeneration: 0")
                .doesNotContain("orderId")
                .doesNotContain("should-not-appear")
                .doesNotContain("secret");

        publish(AmqpNames.DELIVERY_EXHAUSTED, tenantId, exhaustedPayload(eventId, endpointId, 0, 5, 500, "TIMEOUT"));
        Thread.sleep(400);
        assertThat(greenMail.getReceivedMessages()).hasSize(1);
        assertThat(notificationLogRepository.findByTenantIdOrderByCreatedAtAsc(tenantId)).hasSize(1);
    }

    @Test
    void exhaustedWithoutContactIsSkippedAndDoesNotEmail() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        UUID endpointId = UUID.randomUUID();
        publish(
                AmqpNames.DELIVERY_EXHAUSTED,
                tenantId,
                exhaustedPayload(eventId, endpointId, 1, 3, 410, "HTTP_STATUS"));
        await(() -> notificationLogRepository
                .findByTenantIdAndEventIdAndEndpointIdAndReplayGeneration(tenantId, eventId, endpointId, 1)
                .filter(row -> row.getStatus() == NotificationStatus.SKIPPED)
                .isPresent());
        NotificationLog log = notificationLogRepository
                .findByTenantIdAndEventIdAndEndpointIdAndReplayGeneration(tenantId, eventId, endpointId, 1)
                .orElseThrow();
        assertThat(log.getErrorCode()).isEqualTo("NO_CONTACT");
        assertThat(log.getEmailTo()).isNull();
        Thread.sleep(200);
        assertThat(greenMail.getReceivedMessages()).isEmpty();
    }

    @Test
    void tenantIsolationDoesNotEmailTheOtherTenant() throws Exception {
        UUID tenantA = UUID.randomUUID();
        UUID tenantB = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        UUID endpointId = UUID.randomUUID();
        publish(AmqpNames.TENANT_CREATED, tenantA, tenantPayload(tenantA, "a@acme.test", "A"));
        publish(AmqpNames.TENANT_CREATED, tenantB, tenantPayload(tenantB, "b@other.test", "B"));
        await(() -> tenantContactRepository.findByTenantId(tenantA).isPresent()
                && tenantContactRepository.findByTenantId(tenantB).isPresent());

        publish(
                AmqpNames.DELIVERY_EXHAUSTED,
                tenantA,
                exhaustedPayload(eventId, endpointId, 0, 4, 500, "TIMEOUT"));
        await(() -> notificationLogRepository
                .findByTenantIdAndEventIdAndEndpointIdAndReplayGeneration(tenantA, eventId, endpointId, 0)
                .isPresent());
        greenMail.waitForIncomingEmail(5000, 1);
        assertThat(greenMail.getReceivedMessages()[0].getAllRecipients()[0].toString()).contains("a@acme.test");
        assertThat(notificationLogRepository.findByTenantIdOrderByCreatedAtAsc(tenantB)).isEmpty();
    }

    private void publish(String routingKey, UUID tenantId, Map<String, Object> payload) throws Exception {
        MessageEnvelope envelope = new MessageEnvelope(UUID.randomUUID(), tenantId, routingKey, Instant.now(), payload);
        rabbitTemplate.send(
                AmqpNames.TOPIC_EXCHANGE,
                routingKey,
                MessageBuilder.withBody(objectMapper.writeValueAsBytes(envelope))
                        .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                        .setMessageId(envelope.messageId().toString())
                        .build());
    }

    private static Map<String, Object> tenantPayload(UUID tenantId, String email, String name) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("tenantId", tenantId.toString());
        payload.put("email", email);
        payload.put("tenantName", name);
        payload.put("tenantSlug", name.toLowerCase());
        return payload;
    }

    private static Map<String, Object> exhaustedPayload(
            UUID eventId, UUID endpointId, int generation, int attempts, Integer httpStatus, String errorCode) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("eventId", eventId.toString());
        payload.put("endpointId", endpointId.toString());
        payload.put("replayGeneration", generation);
        payload.put("attemptCount", attempts);
        payload.put("lastHttpStatus", httpStatus);
        payload.put("lastErrorCode", errorCode);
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
}
