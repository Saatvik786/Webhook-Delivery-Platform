package com.webhook.platform.event.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "event")
public class EventProperties {

    private final Jwt jwt = new Jwt();
    private final Outbox outbox = new Outbox();
    private final Rematch rematch = new Rematch();

    public Jwt getJwt() {
        return jwt;
    }

    public Outbox getOutbox() {
        return outbox;
    }

    public Rematch getRematch() {
        return rematch;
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

    public static class Rematch {
        private int delayTtlMs = 2000;

        public int getDelayTtlMs() {
            return delayTtlMs;
        }

        public void setDelayTtlMs(int delayTtlMs) {
            this.delayTtlMs = delayTtlMs;
        }
    }
}
