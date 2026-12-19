package com.webhook.platform.notification.alert;

import java.time.Instant;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.webhook.platform.common.amqp.MessageEnvelope;
import com.webhook.platform.notification.amqp.PayloadMaps;
import com.webhook.platform.notification.contact.TenantContact;
import com.webhook.platform.notification.contact.TenantContactRepository;
import com.webhook.platform.notification.log.NotificationLog;
import com.webhook.platform.notification.log.NotificationLogRepository;
import com.webhook.platform.notification.log.NotificationStatus;
import com.webhook.platform.notification.log.ProcessedMessage;
import com.webhook.platform.notification.log.ProcessedMessageRepository;
import com.webhook.platform.notification.mail.ExhaustedEmailComposer;
import com.webhook.platform.notification.mail.NotificationMailer;

@Service
public class NotificationAlertService {

    private static final Logger log = LoggerFactory.getLogger(NotificationAlertService.class);

    private final TenantContactRepository tenantContactRepository;
    private final NotificationLogRepository notificationLogRepository;
    private final ProcessedMessageRepository processedMessageRepository;
    private final NotificationMailer mailer;

    public NotificationAlertService(
            TenantContactRepository tenantContactRepository,
            NotificationLogRepository notificationLogRepository,
            ProcessedMessageRepository processedMessageRepository,
            NotificationMailer mailer) {
        this.tenantContactRepository = tenantContactRepository;
        this.notificationLogRepository = notificationLogRepository;
        this.processedMessageRepository = processedMessageRepository;
        this.mailer = mailer;
    }

    @Transactional
    public void onTenantCreated(MessageEnvelope envelope) {
        if (processedMessageRepository.existsById(envelope.messageId())) {
            return;
        }
        String email = PayloadMaps.requireString(envelope.payload(), "email");
        String name = PayloadMaps.optionalString(envelope.payload(), "tenantName");
        String slug = PayloadMaps.optionalString(envelope.payload(), "tenantSlug");
        Instant now = Instant.now();
        TenantContact contact = tenantContactRepository
                .findByTenantId(envelope.tenantId())
                .orElseGet(() -> new TenantContact(envelope.tenantId(), email, name, slug, now));
        contact.apply(email, name, slug, now);
        tenantContactRepository.save(contact);
        processedMessageRepository.save(new ProcessedMessage(envelope.messageId(), now));
        log.info("Stored tenant contact tenantId={}", envelope.tenantId());
    }

    @Transactional
    public void onDeliveryExhausted(MessageEnvelope envelope) {
        if (processedMessageRepository.existsById(envelope.messageId())) {
            return;
        }
        UUID eventId = PayloadMaps.requireUuid(envelope.payload(), "eventId");
        UUID endpointId = PayloadMaps.requireUuid(envelope.payload(), "endpointId");
        int replayGeneration = PayloadMaps.optionalInt(envelope.payload(), "replayGeneration", 0);
        int attemptCount = PayloadMaps.optionalInt(envelope.payload(), "attemptCount", 0);
        Integer lastHttpStatus = PayloadMaps.optionalInteger(envelope.payload(), "lastHttpStatus");
        String lastErrorCode = PayloadMaps.optionalString(envelope.payload(), "lastErrorCode");
        Instant now = Instant.now();
        if (notificationLogRepository.existsByTenantIdAndEventIdAndEndpointIdAndReplayGeneration(
                envelope.tenantId(), eventId, endpointId, replayGeneration)) {
            processedMessageRepository.save(new ProcessedMessage(envelope.messageId(), now));
            log.info(
                    "Duplicate exhausted notification ignored tenantId={} eventId={} endpointId={} generation={}",
                    envelope.tenantId(),
                    eventId,
                    endpointId,
                    replayGeneration);
            return;
        }
        TenantContact contact = tenantContactRepository.findByTenantId(envelope.tenantId()).orElse(null);
        if (contact == null) {
            saveLog(
                    envelope,
                    eventId,
                    endpointId,
                    replayGeneration,
                    null,
                    NotificationStatus.SKIPPED,
                    "NO_CONTACT",
                    now);
            log.info(
                    "Skipped exhausted email; no contact tenantId={} eventId={} endpointId={}",
                    envelope.tenantId(),
                    eventId,
                    endpointId);
            return;
        }
        String body = ExhaustedEmailComposer.body(
                envelope.tenantId(), eventId, endpointId, replayGeneration, attemptCount, lastHttpStatus, lastErrorCode);
        mailer.send(contact.getEmail(), ExhaustedEmailComposer.subject(), body);
        try {
            saveLog(
                    envelope,
                    eventId,
                    endpointId,
                    replayGeneration,
                    contact.getEmail(),
                    NotificationStatus.SENT,
                    null,
                    now);
        } catch (DataIntegrityViolationException ex) {
            processedMessageRepository.save(new ProcessedMessage(envelope.messageId(), now));
            log.info(
                    "Lost notification race tenantId={} eventId={} endpointId={} generation={}",
                    envelope.tenantId(),
                    eventId,
                    endpointId,
                    replayGeneration);
        }
        log.info(
                "Recorded exhausted email tenantId={} eventId={} endpointId={} generation={} errorCode={}",
                envelope.tenantId(),
                eventId,
                endpointId,
                replayGeneration,
                lastErrorCode);
    }

    private void saveLog(
            MessageEnvelope envelope,
            UUID eventId,
            UUID endpointId,
            int replayGeneration,
            String emailTo,
            NotificationStatus status,
            String errorCode,
            Instant now) {
        notificationLogRepository.saveAndFlush(new NotificationLog(
                UUID.randomUUID(),
                envelope.tenantId(),
                eventId,
                endpointId,
                replayGeneration,
                envelope.messageId(),
                emailTo,
                status,
                errorCode,
                now));
        processedMessageRepository.save(new ProcessedMessage(envelope.messageId(), now));
    }
}
