package com.webhook.platform.delivery.http;

public final class ErrorCodes {

    public static final String TIMEOUT = "TIMEOUT";
    public static final String CONNECTION = "CONNECTION";
    public static final String SSL = "SSL";
    public static final String HTTP_STATUS = "HTTP_STATUS";
    public static final String SSRF_BLOCKED = "SSRF_BLOCKED";
    public static final String REDIRECT_DISALLOWED = "REDIRECT_DISALLOWED";
    public static final String LEASE_EXPIRED = "LEASE_EXPIRED";
    public static final String PROJECTION_NOT_READY = "PROJECTION_NOT_READY";
    public static final String ENDPOINT_INACTIVE = "ENDPOINT_INACTIVE";

    private ErrorCodes() {
    }
}
