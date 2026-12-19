package com.webhook.platform.gateway.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "gateway")
public class PlatformGatewayProperties {

    private final Jwt jwt = new Jwt();
    private final ApiKey apiKey = new ApiKey();
    private final Auth auth = new Auth();
    private final RateLimit rateLimit = new RateLimit();
    private String internalGatewaySecret = "";

    public Jwt getJwt() {
        return jwt;
    }

    public ApiKey getApiKey() {
        return apiKey;
    }

    public Auth getAuth() {
        return auth;
    }

    public RateLimit getRateLimit() {
        return rateLimit;
    }

    public String getInternalGatewaySecret() {
        return internalGatewaySecret;
    }

    public void setInternalGatewaySecret(String internalGatewaySecret) {
        this.internalGatewaySecret = internalGatewaySecret;
    }

    public static class Jwt {
        private String issuer = "webhook-platform-auth";
        private String publicKey = "";
        private String publicKeyPath = "";

        public String getIssuer() {
            return issuer;
        }

        public void setIssuer(String issuer) {
            this.issuer = issuer;
        }

        public String getPublicKey() {
            return publicKey;
        }

        public void setPublicKey(String publicKey) {
            this.publicKey = publicKey;
        }

        public String getPublicKeyPath() {
            return publicKeyPath;
        }

        public void setPublicKeyPath(String publicKeyPath) {
            this.publicKeyPath = publicKeyPath;
        }
    }

    public static class ApiKey {
        private String pepper = "";
        private Duration cacheTtl = Duration.ofSeconds(45);

        public String getPepper() {
            return pepper;
        }

        public void setPepper(String pepper) {
            this.pepper = pepper;
        }

        public Duration getCacheTtl() {
            return cacheTtl;
        }

        public void setCacheTtl(Duration cacheTtl) {
            this.cacheTtl = cacheTtl;
        }
    }

    public static class Auth {
        private String baseUri = "lb://AUTH-SERVICE";

        public String getBaseUri() {
            return baseUri;
        }

        public void setBaseUri(String baseUri) {
            this.baseUri = baseUri;
        }
    }

    public static class RateLimit {
        private int ipAuthPerMinute = 10;
        private int tenantDefaultPerMinute = 120;

        public int getIpAuthPerMinute() {
            return ipAuthPerMinute;
        }

        public void setIpAuthPerMinute(int ipAuthPerMinute) {
            this.ipAuthPerMinute = ipAuthPerMinute;
        }

        public int getTenantDefaultPerMinute() {
            return tenantDefaultPerMinute;
        }

        public void setTenantDefaultPerMinute(int tenantDefaultPerMinute) {
            this.tenantDefaultPerMinute = tenantDefaultPerMinute;
        }
    }
}
