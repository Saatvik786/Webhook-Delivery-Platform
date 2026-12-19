package com.webhook.platform.delivery.amqp;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import com.webhook.platform.common.amqp.AmqpNames;
import com.webhook.platform.common.amqp.MessageEnvelope;
import com.webhook.platform.delivery.projection.EndpointProjectionService;
import com.webhook.platform.delivery.work.DeliveryWorkService;

@Component
public class DeliveryAmqpListeners {

    private static final Logger log = LoggerFactory.getLogger(DeliveryAmqpListeners.class);

    private final EnvelopeParser envelopeParser;
    private final EndpointProjectionService endpointProjectionService;
    private final DeliveryWorkService deliveryWorkService;

    public DeliveryAmqpListeners(
            EnvelopeParser envelopeParser,
            EndpointProjectionService endpointProjectionService,
            DeliveryWorkService deliveryWorkService) {
        this.envelopeParser = envelopeParser;
        this.endpointProjectionService = endpointProjectionService;
        this.deliveryWorkService = deliveryWorkService;
    }

    @RabbitListener(queues = AmqpNames.DELIVERY_ENDPOINTS_QUEUE)
    public void onEndpointConfig(Message message) {
        MessageEnvelope envelope = envelopeParser.parseOrReject(message.getBody());
        log.info(
                "Consumed endpoint projection type={} messageId={} tenantId={}",
                envelope.type(),
                envelope.messageId(),
                envelope.tenantId());
        try {
            endpointProjectionService.applyConfig(envelope);
        } catch (IllegalArgumentException ex) {
            throw new AmqpRejectAndDontRequeueException("invalid endpoint projection", ex);
        }
    }

    @RabbitListener(queues = AmqpNames.DELIVERY_SECRETS_QUEUE)
    public void onEndpointSecret(Message message) {
        MessageEnvelope envelope = envelopeParser.parseOrReject(message.getBody());
        log.info(
                "Consumed secret projection messageId={} tenantId={} endpointMessageType={}",
                envelope.messageId(),
                envelope.tenantId(),
                envelope.type());
        try {
            endpointProjectionService.applySecret(envelope);
        } catch (IllegalArgumentException ex) {
            throw new AmqpRejectAndDontRequeueException("invalid secret projection", ex);
        }
    }

    @RabbitListener(queues = AmqpNames.DELIVERY_WORK_QUEUE)
    public void onWork(Message message) {
        MessageEnvelope envelope = envelopeParser.parseOrReject(message.getBody());
        log.info(
                "Consumed work type={} messageId={} tenantId={}",
                envelope.type(),
                envelope.messageId(),
                envelope.tenantId());
        try {
            switch (envelope.type()) {
                case AmqpNames.DELIVERY_REQUESTED -> deliveryWorkService.onDeliveryRequested(envelope);
                case AmqpNames.DELIVERY_REPLAY_REQUESTED -> deliveryWorkService.onReplayRequested(envelope);
                case AmqpNames.DELIVERY_WAKEUP -> deliveryWorkService.onWakeup(envelope);
                default -> log.warn("Ignoring work type={}", envelope.type());
            }
        } catch (IllegalArgumentException ex) {
            throw new AmqpRejectAndDontRequeueException("invalid work payload", ex);
        }
    }
}
