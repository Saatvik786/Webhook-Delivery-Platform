package com.webhook.platform.delivery.projection;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

import com.webhook.platform.delivery.crypto.EncryptedSecret;

@Entity
@Table(name = "endpoint_projections")
@IdClass(EndpointProjectionId.class)
public class EndpointProjection {

    @Id
    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Id
    @Column(name = "endpoint_id", nullable = false)
    private UUID endpointId;

    @Column(length = 2048)
    private String url;

    @Column(name = "secret_ciphertext")
    private byte[] secretCiphertext;

    @Column(name = "secret_iv")
    private byte[] secretIv;

    @Column(name = "secret_tag")
    private byte[] secretTag;

    @Column(name = "config_version", nullable = false)
    private long configVersion;

    @Column(name = "secret_version", nullable = false)
    private long secretVersion;

    @Column(name = "timeout_ms", nullable = false)
    private int timeoutMs;

    @Column(name = "max_retries", nullable = false)
    private int maxRetries;

    @Column(nullable = false, length = 32)
    private String status;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected EndpointProjection() {
    }

    public EndpointProjection(UUID tenantId, UUID endpointId, Instant now) {
        this.tenantId = tenantId;
        this.endpointId = endpointId;
        this.status = "UNKNOWN";
        this.configVersion = 0;
        this.secretVersion = 0;
        this.timeoutMs = 10_000;
        this.maxRetries = 5;
        this.updatedAt = now;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getEndpointId() {
        return endpointId;
    }

    public String getUrl() {
        return url;
    }

    public long getConfigVersion() {
        return configVersion;
    }

    public long getSecretVersion() {
        return secretVersion;
    }

    public int getTimeoutMs() {
        return timeoutMs;
    }

    public int getMaxRetries() {
        return maxRetries;
    }

    public String getStatus() {
        return status;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public boolean isActive() {
        return "ACTIVE".equals(status);
    }

    public boolean isInactive() {
        return "DELETED".equals(status) || "DISABLED".equals(status);
    }

    public boolean hasCiphertext() {
        return secretVersion >= 1 && secretCiphertext != null && secretIv != null && secretTag != null;
    }

    public boolean isHttpReady() {
        return isActive() && url != null && !url.isBlank() && hasCiphertext();
    }

    public EncryptedSecret encryptedSecret() {
        return new EncryptedSecret(secretCiphertext, secretIv, secretTag);
    }

    public void applyConfig(String url, String status, int timeoutMs, int maxRetries, long configVersion, Instant now) {
        this.url = url;
        this.status = status;
        this.timeoutMs = timeoutMs;
        this.maxRetries = maxRetries;
        this.configVersion = configVersion;
        this.updatedAt = now;
    }

    public void applySecret(byte[] ciphertext, byte[] iv, byte[] tag, long secretVersion, Instant now) {
        this.secretCiphertext = ciphertext;
        this.secretIv = iv;
        this.secretTag = tag;
        this.secretVersion = secretVersion;
        this.updatedAt = now;
    }
}
