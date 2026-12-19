package com.webhook.platform.event.amqp;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import com.webhook.platform.common.amqp.AmqpNames;
import com.webhook.platform.common.amqp.MessageEnvelope;
import com.webhook.platform.event.projection.ProjectionService;
import com.webhook.platform.event.projection.RematchService;

@Component
public class EventAmqpListeners {

    private static final Logger log = LoggerFactory.getLogger(EventAmqpListeners.class);

    private final EnvelopeParser envelopeParser;
    private final ProjectionService projectionService;
    private final RematchService rematchService;

    public EventAmqpListeners(
            EnvelopeParser envelopeParser, ProjectionService projectionService, RematchService rematchService) {
        this.envelopeParser = envelopeParser;
        this.projectionService = projectionService;
        this.rematchService = rematchService;
    }

    @RabbitListener(queues = AmqpNames.EVENT_SUBSCRIPTIONS_QUEUE)
    public void onSubscriptionProjection(Message message) {
        MessageEnvelope envelope = envelopeParser.parseOrReject(message.getBody());
        log.info(
                "Consumed projection type={} messageId={} tenantId={}",
                envelope.type(),
                envelope.messageId(),
                envelope.tenantId());
        try {
            projectionService.applyConfigOrSubscription(envelope);
        } catch (IllegalArgumentException ex) {
            throw new AmqpRejectAndDontRequeueException("invalid projection payload", ex);
        }
    }

    @RabbitListener(queues = AmqpNames.EVENT_DELIVERY_STATUS_QUEUE)
    public void onDeliveryStatus(Message message) {
        MessageEnvelope envelope = envelopeParser.parseOrReject(message.getBody());
        log.info(
                "Consumed delivery-status type={} messageId={} tenantId={}",
                envelope.type(),
                envelope.messageId(),
                envelope.tenantId());
        try {
            projectionService.applyDeliveryStatus(envelope);
        } catch (IllegalArgumentException ex) {
            throw new AmqpRejectAndDontRequeueException("invalid delivery-status payload", ex);
        }
    }

    @RabbitListener(queues = AmqpNames.EVENT_REMATCH_QUEUE)
    public void onRematch(Message message) {
        MessageEnvelope envelope = envelopeParser.parseOrReject(message.getBody());
        log.info("Consumed rematch messageId={} tenantId={}", envelope.messageId(), envelope.tenantId());
        try {
            rematchService.rematch(envelope);
        } catch (IllegalArgumentException ex) {
            throw new AmqpRejectAndDontRequeueException("invalid rematch payload", ex);
        }
    }
}
