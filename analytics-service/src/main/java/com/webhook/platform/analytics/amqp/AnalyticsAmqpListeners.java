package com.webhook.platform.analytics.amqp;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import com.webhook.platform.common.amqp.AmqpNames;
import com.webhook.platform.common.amqp.MessageEnvelope;
import com.webhook.platform.analytics.fact.FactIngestService;

@Component
public class AnalyticsAmqpListeners {

    private static final Logger log = LoggerFactory.getLogger(AnalyticsAmqpListeners.class);

    private final EnvelopeParser envelopeParser;
    private final FactIngestService factIngestService;

    public AnalyticsAmqpListeners(EnvelopeParser envelopeParser, FactIngestService factIngestService) {
        this.envelopeParser = envelopeParser;
        this.factIngestService = factIngestService;
    }

    @RabbitListener(queues = AmqpNames.ANALYTICS_FACTS_QUEUE)
    public void onFact(Message message) {
        MessageEnvelope envelope = envelopeParser.parseOrReject(message.getBody());
        log.info(
                "Consumed fact type={} messageId={} tenantId={}",
                envelope.type(),
                envelope.messageId(),
                envelope.tenantId());
        try {
            factIngestService.ingest(envelope);
        } catch (IllegalArgumentException ex) {
            throw new AmqpRejectAndDontRequeueException("invalid fact payload", ex);
        }
    }
}
