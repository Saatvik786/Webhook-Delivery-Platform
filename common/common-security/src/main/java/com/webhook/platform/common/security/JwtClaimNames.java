package com.webhook.platform.common.security;

public final class JwtClaimNames {

    public static final String TENANT_ID = "tenantId";
    public static final String ROLE = "role";
    public static final String TOKEN_TYPE = "typ";
    public static final String SCOPES = "scopes";
    public static final String TOKEN_TYPE_USER = "user";
    public static final String TOKEN_TYPE_API_KEY = "api_key";

    private JwtClaimNames() {
    }
}
