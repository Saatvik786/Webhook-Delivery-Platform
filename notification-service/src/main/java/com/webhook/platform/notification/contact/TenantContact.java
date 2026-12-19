package com.webhook.platform.notification.contact;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "tenant_contacts")
public class TenantContact {

    @Id
    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(nullable = false, length = 320)
    private String email;

    @Column(name = "tenant_name", length = 200)
    private String tenantName;

    @Column(name = "tenant_slug", length = 100)
    private String tenantSlug;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected TenantContact() {
    }

    public TenantContact(UUID tenantId, String email, String tenantName, String tenantSlug, Instant now) {
        this.tenantId = tenantId;
        this.email = email;
        this.tenantName = tenantName;
        this.tenantSlug = tenantSlug;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public String getEmail() {
        return email;
    }

    public String getTenantName() {
        return tenantName;
    }

    public String getTenantSlug() {
        return tenantSlug;
    }

    public void apply(String email, String tenantName, String tenantSlug, Instant now) {
        this.email = email;
        this.tenantName = tenantName;
        this.tenantSlug = tenantSlug;
        this.updatedAt = now;
    }
}
