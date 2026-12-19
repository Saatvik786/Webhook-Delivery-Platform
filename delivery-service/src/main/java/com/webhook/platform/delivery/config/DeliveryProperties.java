package com.webhook.platform.delivery.config;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "delivery")
public class DeliveryProperties {

    private UUID workerId;
    private final Secret secret = new Secret();
    private final Ssrf ssrf = new Ssrf();
    private final Http http = new Http();
    private final Prepare prepare = new Prepare();
    private final Retry retry = new Retry();
    private final Outbox outbox = new Outbox();
    private final Sweeper sweeper = new Sweeper();

    public UUID getWorkerId() {
        return workerId;
    }

    public void setWorkerId(UUID workerId) {
        this.workerId = workerId;
    }

    public Secret getSecret() {
        return secret;
    }

    public Ssrf getSsrf() {
        return ssrf;
    }

    public Http getHttp() {
        return http;
    }

    public Prepare getPrepare() {
        return prepare;
    }

    public Retry getRetry() {
        return retry;
    }

    public Outbox getOutbox() {
        return outbox;
    }

    public Sweeper getSweeper() {
        return sweeper;
    }

    public static class Secret {
        private String kek = "";

        public String getKek() {
            return kek;
        }

        public void setKek(String kek) {
            this.kek = kek;
        }
    }

    public static class Ssrf {
        private boolean enforce = true;

        public boolean isEnforce() {
            return enforce;
        }

        public void setEnforce(boolean enforce) {
            this.enforce = enforce;
        }
    }

    public static class Http {
        private int connectTimeoutMs = 2000;
        private int platformTimeoutCapMs = 30_000;
        private int leaseBufferMs = 5000;

        public int getConnectTimeoutMs() {
            return connectTimeoutMs;
        }

        public void setConnectTimeoutMs(int connectTimeoutMs) {
            this.connectTimeoutMs = connectTimeoutMs;
        }

        public int getPlatformTimeoutCapMs() {
            return platformTimeoutCapMs;
        }

        public void setPlatformTimeoutCapMs(int platformTimeoutCapMs) {
            this.platformTimeoutCapMs = platformTimeoutCapMs;
        }

        public int getLeaseBufferMs() {
            return leaseBufferMs;
        }

        public void setLeaseBufferMs(int leaseBufferMs) {
            this.leaseBufferMs = leaseBufferMs;
        }
    }

    public static class Prepare {
        private int maxRetries = 10;
        private int delayMs = 5000;

        public int getMaxRetries() {
            return maxRetries;
        }

        public void setMaxRetries(int maxRetries) {
            this.maxRetries = maxRetries;
        }

        public int getDelayMs() {
            return delayMs;
        }

        public void setDelayMs(int delayMs) {
            this.delayMs = delayMs;
        }
    }

    public static class Retry {
        private List<Integer> delaysMs = new ArrayList<>(List.of(5000, 30_000, 120_000, 600_000, 1_800_000));

        public List<Integer> getDelaysMs() {
            return delaysMs;
        }

        public void setDelaysMs(List<Integer> delaysMs) {
            this.delaysMs = delaysMs;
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

    public static class Sweeper {
        private boolean enabled = true;
        private long delayMs = 2000;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public long getDelayMs() {
            return delayMs;
        }

        public void setDelayMs(long delayMs) {
            this.delayMs = delayMs;
        }
    }
}
