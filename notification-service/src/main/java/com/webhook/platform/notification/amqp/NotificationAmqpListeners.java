package com.webhook.platform.notification.amqp;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import com.webhook.platform.common.amqp.AmqpNames;
import com.webhook.platform.common.amqp.MessageEnvelope;
import com.webhook.platform.notification.alert.NotificationAlertService;

@Component
public class NotificationAmqpListeners {

    private static final Logger log = LoggerFactory.getLogger(NotificationAmqpListeners.class);

    private final EnvelopeParser envelopeParser;
    private final NotificationAlertService alertService;

    public NotificationAmqpListeners(EnvelopeParser envelopeParser, NotificationAlertService alertService) {
        this.envelopeParser = envelopeParser;
        this.alertService = alertService;
    }

    @RabbitListener(queues = AmqpNames.NOTIFICATION_ALERTS_QUEUE)
    public void onAlert(Message message) {
        MessageEnvelope envelope = envelopeParser.parseOrReject(message.getBody());
        log.info(
                "Consumed alert type={} messageId={} tenantId={}",
                envelope.type(),
                envelope.messageId(),
                envelope.tenantId());
        try {
            switch (envelope.type()) {
                case AmqpNames.TENANT_CREATED -> alertService.onTenantCreated(envelope);
                case AmqpNames.DELIVERY_EXHAUSTED -> alertService.onDeliveryExhausted(envelope);
                default -> log.warn("Ignoring alert type={}", envelope.type());
            }
        } catch (IllegalArgumentException ex) {
            throw new AmqpRejectAndDontRequeueException("invalid alert payload", ex);
        }
    }
}
