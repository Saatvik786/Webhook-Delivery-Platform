package com.webhook.platform.webhook.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "webhook")
public class WebhookProperties {

    private final Jwt jwt = new Jwt();
    private final Secret secret = new Secret();
    private final Outbox outbox = new Outbox();

    public Jwt getJwt() {
        return jwt;
    }

    public Secret getSecret() {
        return secret;
    }

    public Outbox getOutbox() {
        return outbox;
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

    public static class Secret {
        private String kek = "";
        private int keyVersion = 1;

        public String getKek() {
            return kek;
        }

        public void setKek(String kek) {
            this.kek = kek;
        }

        public int getKeyVersion() {
            return keyVersion;
        }

        public void setKeyVersion(int keyVersion) {
            this.keyVersion = keyVersion;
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
