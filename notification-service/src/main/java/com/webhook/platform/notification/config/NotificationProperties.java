package com.webhook.platform.notification.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "notification")
public class NotificationProperties {

    private final Mail mail = new Mail();

    public Mail getMail() {
        return mail;
    }

    public static class Mail {
        private String from = "webhook-platform@localhost";

        public String getFrom() {
            return from;
        }

        public void setFrom(String from) {
            this.from = from;
        }
    }
}
