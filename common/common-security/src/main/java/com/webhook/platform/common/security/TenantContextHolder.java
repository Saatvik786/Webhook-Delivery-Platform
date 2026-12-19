package com.webhook.platform.common.security;

public final class TenantContextHolder {

    private static final ThreadLocal<TenantContext> CURRENT = new ThreadLocal<>();

    private TenantContextHolder() {
    }

    public static void set(TenantContext context) {
        CURRENT.set(context);
    }

    public static TenantContext require() {
        TenantContext context = CURRENT.get();
        if (context == null || context.tenantId() == null) {
            throw new IllegalStateException("Tenant context is not set");
        }
        return context;
    }

    public static void clear() {
        CURRENT.remove();
    }
}
