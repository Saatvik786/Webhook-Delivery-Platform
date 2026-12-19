package com.webhook.platform.notification.amqp;

import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.webhook.platform.common.amqp.MessageEnvelope;

@Component
public class EnvelopeParser {

    private final ObjectMapper objectMapper;

    public EnvelopeParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public MessageEnvelope parseOrReject(byte[] body) {
        try {
            MessageEnvelope envelope = objectMapper.readValue(body, MessageEnvelope.class);
            if (envelope == null
                    || envelope.messageId() == null
                    || envelope.tenantId() == null
                    || envelope.type() == null
                    || envelope.type().isBlank()) {
                throw new AmqpRejectAndDontRequeueException("envelope missing messageId, tenantId, or type");
            }
            return envelope;
        } catch (AmqpRejectAndDontRequeueException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new AmqpRejectAndDontRequeueException("unreadable envelope", ex);
        }
    }
}
