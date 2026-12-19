package com.webhook.platform.notification.log;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "notification_log")
public class NotificationLog {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "event_id", nullable = false)
    private UUID eventId;

    @Column(name = "endpoint_id", nullable = false)
    private UUID endpointId;

    @Column(name = "replay_generation", nullable = false)
    private int replayGeneration;

    @Column(name = "message_id", nullable = false)
    private UUID messageId;

    @Column(name = "email_to", length = 320)
    private String emailTo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private NotificationStatus status;

    @Column(name = "error_code", length = 64)
    private String errorCode;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected NotificationLog() {
    }

    public NotificationLog(
            UUID id,
            UUID tenantId,
            UUID eventId,
            UUID endpointId,
            int replayGeneration,
            UUID messageId,
            String emailTo,
            NotificationStatus status,
            String errorCode,
            Instant createdAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.eventId = eventId;
        this.endpointId = endpointId;
        this.replayGeneration = replayGeneration;
        this.messageId = messageId;
        this.emailTo = emailTo;
        this.status = status;
        this.errorCode = errorCode;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getEventId() {
        return eventId;
    }

    public UUID getEndpointId() {
        return endpointId;
    }

    public int getReplayGeneration() {
        return replayGeneration;
    }

    public UUID getMessageId() {
        return messageId;
    }

    public String getEmailTo() {
        return emailTo;
    }

    public NotificationStatus getStatus() {
        return status;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
