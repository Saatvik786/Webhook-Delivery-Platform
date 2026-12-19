package com.webhook.platform.webhook.endpoint;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import com.webhook.platform.webhook.crypto.EncryptedSecret;

@Entity
@Table(name = "endpoints")
public class Endpoint {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(nullable = false, length = 2048)
    private String url;

    @Column(length = 500)
    private String description;

    @Column(name = "secret_ciphertext", nullable = false)
    private byte[] secretCiphertext;

    @Column(name = "secret_iv", nullable = false)
    private byte[] secretIv;

    @Column(name = "secret_tag", nullable = false)
    private byte[] secretTag;

    @Column(name = "key_version", nullable = false)
    private int keyVersion;

    @Column(name = "config_version", nullable = false)
    private long configVersion;

    @Column(name = "secret_version", nullable = false)
    private long secretVersion;

    @Column(name = "subscription_version", nullable = false)
    private long subscriptionVersion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private EndpointStatus status;

    @Column(name = "timeout_ms", nullable = false)
    private int timeoutMs;

    @Column(name = "max_retries", nullable = false)
    private int maxRetries;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Endpoint() {
    }

    public Endpoint(
            UUID id,
            UUID tenantId,
            String url,
            String description,
            EncryptedSecret secret,
            int timeoutMs,
            int maxRetries,
            Instant now) {
        this.id = id;
        this.tenantId = tenantId;
        this.url = url;
        this.description = description;
        applySecretInternal(secret);
        this.configVersion = 1;
        this.secretVersion = 1;
        this.subscriptionVersion = 0;
        this.status = EndpointStatus.ACTIVE;
        this.timeoutMs = timeoutMs;
        this.maxRetries = maxRetries;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void updateConfig(String url, String description, int timeoutMs, int maxRetries, EndpointStatus status, Instant now) {
        this.url = url;
        this.description = description;
        this.timeoutMs = timeoutMs;
        this.maxRetries = maxRetries;
        this.status = status;
        this.configVersion++;
        this.updatedAt = now;
    }

    public void rotateSecret(EncryptedSecret secret, Instant now) {
        applySecretInternal(secret);
        this.secretVersion++;
        this.updatedAt = now;
    }

    public void markDeleted(Instant now) {
        this.status = EndpointStatus.DELETED;
        this.configVersion++;
        this.updatedAt = now;
    }

    public void bumpSubscriptionVersion(Instant now) {
        this.subscriptionVersion++;
        this.updatedAt = now;
    }

    public EncryptedSecret encryptedSecret() {
        return new EncryptedSecret(secretCiphertext, secretIv, secretTag, keyVersion);
    }

    private void applySecretInternal(EncryptedSecret secret) {
        this.secretCiphertext = secret.ciphertext();
        this.secretIv = secret.iv();
        this.secretTag = secret.tag();
        this.keyVersion = secret.keyVersion();
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public String getUrl() {
        return url;
    }

    public String getDescription() {
        return description;
    }

    public int getKeyVersion() {
        return keyVersion;
    }

    public long getConfigVersion() {
        return configVersion;
    }

    public long getSecretVersion() {
        return secretVersion;
    }

    public long getSubscriptionVersion() {
        return subscriptionVersion;
    }

    public EndpointStatus getStatus() {
        return status;
    }

    public int getTimeoutMs() {
        return timeoutMs;
    }

    public int getMaxRetries() {
        return maxRetries;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
