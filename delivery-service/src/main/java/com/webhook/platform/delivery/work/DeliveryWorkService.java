package com.webhook.platform.delivery.work;

import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.webhook.platform.common.amqp.MessageEnvelope;
import com.webhook.platform.delivery.amqp.PayloadMaps;
import com.webhook.platform.delivery.http.HttpPostResult;

@Service
public class DeliveryWorkService {

    private static final Logger log = LoggerFactory.getLogger(DeliveryWorkService.class);

    private final DeliveryRepository deliveryRepository;
    private final DeliveryInboxService inboxService;
    private final LeaseService leaseService;
    private final DeliveryExecutor deliveryExecutor;

    public DeliveryWorkService(
            DeliveryRepository deliveryRepository,
            DeliveryInboxService inboxService,
            LeaseService leaseService,
            DeliveryExecutor deliveryExecutor) {
        this.deliveryRepository = deliveryRepository;
        this.inboxService = inboxService;
        this.leaseService = leaseService;
        this.deliveryExecutor = deliveryExecutor;
    }

    public void onDeliveryRequested(MessageEnvelope envelope) {
        UUID eventId = PayloadMaps.requireUuid(envelope.payload(), "eventId");
        UUID endpointId = PayloadMaps.requireUuid(envelope.payload(), "endpointId");
        String eventType = PayloadMaps.requireString(envelope.payload(), "eventType");
        Map<String, Object> payload = PayloadMaps.optionalMap(envelope.payload(), "payload");
        Delivery delivery = inboxService.ensureDelivery(envelope, eventId, endpointId, eventType, payload);
        process(delivery.getId());
    }

    public void onReplayRequested(MessageEnvelope envelope) {
        UUID eventId = PayloadMaps.requireUuid(envelope.payload(), "eventId");
        UUID endpointId = PayloadMaps.requireUuid(envelope.payload(), "endpointId");
        UUID replayId = PayloadMaps.requireUuid(envelope.payload(), "replayId");
        String eventType = PayloadMaps.requireString(envelope.payload(), "eventType");
        Map<String, Object> payload = PayloadMaps.optionalMap(envelope.payload(), "payload");
        UUID deliveryId = inboxService.applyReplay(envelope, replayId, eventId, endpointId, eventType, payload);
        if (deliveryId != null) {
            process(deliveryId);
        }
    }

    public void onWakeup(MessageEnvelope envelope) {
        UUID deliveryId = PayloadMaps.requireUuid(envelope.payload(), "deliveryId");
        Delivery delivery = deliveryRepository.findById(deliveryId).orElse(null);
        if (delivery == null || !delivery.getTenantId().equals(envelope.tenantId())) {
            log.warn("Wakeup skipped unknown deliveryId={} tenantId={}", deliveryId, envelope.tenantId());
            inboxService.markProcessed(envelope.messageId());
            return;
        }
        inboxService.markProcessed(envelope.messageId());
        process(deliveryId);
    }

    public void process(UUID deliveryId) {
        var claimed = leaseService.claim(deliveryId);
        if (claimed.isEmpty()) {
            return;
        }
        HttpPostResult result = deliveryExecutor.execute(claimed.get());
        boolean won = leaseService.complete(claimed.get(), result);
        if (!won) {
            log.info("Not starting another POST after lost lease deliveryId={}", deliveryId);
        }
    }
}
