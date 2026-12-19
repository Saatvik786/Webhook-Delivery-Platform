package com.webhook.platform.auth.outbox;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.webhook.platform.auth.config.AuthProperties;

@Component
public class OutboxPoller {

    private static final Logger log = LoggerFactory.getLogger(OutboxPoller.class);

    private final OutboxEventRepository repository;
    private final RabbitTemplate rabbitTemplate;
    private final AuthProperties properties;

    public OutboxPoller(
            OutboxEventRepository repository, RabbitTemplate rabbitTemplate, AuthProperties properties) {
        this.repository = repository;
        this.rabbitTemplate = rabbitTemplate;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${auth.outbox.poll-delay-ms:200}")
    @Transactional
    public void scheduledPublish() {
        if (!properties.getOutbox().isPollerEnabled()) {
            return;
        }
        publishBatch();
    }

    @Transactional
    public int publishBatch() {
        int batchSize = properties.getOutbox().getBatchSize();
        var unpublished = repository.lockUnpublished(PageRequest.of(0, batchSize));
        int published = 0;
        for (OutboxEvent event : unpublished) {
            try {
                Message message = MessageBuilder.withBody(event.getEnvelope().getBytes(StandardCharsets.UTF_8))
                        .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                        .setMessageId(event.getMessageId().toString())
                        .build();
                rabbitTemplate.send(event.getExchange(), event.getRoutingKey(), message);
                event.markPublished(Instant.now());
                published++;
                log.info(
                        "Published outbox id={} type={} tenantId={}",
                        event.getId(),
                        event.getRoutingKey(),
                        event.getTenantId());
            } catch (Exception ex) {
                log.error(
                        "Outbox publish failed id={} type={}; stopping batch to preserve order",
                        event.getId(),
                        event.getRoutingKey());
                break;
            }
        }
        return published;
    }
}
