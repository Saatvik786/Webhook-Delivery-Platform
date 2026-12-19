package com.webhook.platform.auth.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "auth")
public class AuthProperties {

    private final Jwt jwt = new Jwt();
    private final ApiKey apiKey = new ApiKey();
    private final Outbox outbox = new Outbox();
    private String internalGatewaySecret = "";

    public Jwt getJwt() {
        return jwt;
    }

    public ApiKey getApiKey() {
        return apiKey;
    }

    public Outbox getOutbox() {
        return outbox;
    }

    public String getInternalGatewaySecret() {
        return internalGatewaySecret;
    }

    public void setInternalGatewaySecret(String internalGatewaySecret) {
        this.internalGatewaySecret = internalGatewaySecret;
    }

    public static class Jwt {
        private String issuer = "webhook-platform-auth";
        private Duration accessTokenTtl = Duration.ofMinutes(15);
        private Duration refreshTokenTtl = Duration.ofDays(7);
        private Duration apiKeyTokenTtl = Duration.ofSeconds(60);
        private String privateKey = "";
        private String publicKey = "";
        private String privateKeyPath = "";
        private String publicKeyPath = "";

        public String getIssuer() {
            return issuer;
        }

        public void setIssuer(String issuer) {
            this.issuer = issuer;
        }

        public Duration getAccessTokenTtl() {
            return accessTokenTtl;
        }

        public void setAccessTokenTtl(Duration accessTokenTtl) {
            this.accessTokenTtl = accessTokenTtl;
        }

        public Duration getRefreshTokenTtl() {
            return refreshTokenTtl;
        }

        public void setRefreshTokenTtl(Duration refreshTokenTtl) {
            this.refreshTokenTtl = refreshTokenTtl;
        }

        public Duration getApiKeyTokenTtl() {
            return apiKeyTokenTtl;
        }

        public void setApiKeyTokenTtl(Duration apiKeyTokenTtl) {
            this.apiKeyTokenTtl = apiKeyTokenTtl;
        }

        public String getPrivateKey() {
            return privateKey;
        }

        public void setPrivateKey(String privateKey) {
            this.privateKey = privateKey;
        }

        public String getPublicKey() {
            return publicKey;
        }

        public void setPublicKey(String publicKey) {
            this.publicKey = publicKey;
        }

        public String getPrivateKeyPath() {
            return privateKeyPath;
        }

        public void setPrivateKeyPath(String privateKeyPath) {
            this.privateKeyPath = privateKeyPath;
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

        public String getPepper() {
            return pepper;
        }

        public void setPepper(String pepper) {
            this.pepper = pepper;
        }
    }

    public static class Outbox {
        private boolean pollerEnabled = true;
        private long pollDelayMs = 200;
        private int batchSize = 50;

        public boolean isPollerEnabled() {
            return pollerEnabled;
        }

        public void setPollerEnabled(boolean pollerEnabled) {
            this.pollerEnabled = pollerEnabled;
        }

        public long getPollDelayMs() {
            return pollDelayMs;
        }

        public void setPollDelayMs(long pollDelayMs) {
            this.pollDelayMs = pollDelayMs;
        }

        public int getBatchSize() {
            return batchSize;
        }

        public void setBatchSize(int batchSize) {
            this.batchSize = batchSize;
        }
    }
}
