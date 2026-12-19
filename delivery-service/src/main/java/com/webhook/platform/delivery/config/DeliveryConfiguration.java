package com.webhook.platform.delivery.config;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(DeliveryProperties.class)
public class DeliveryConfiguration {

    private static final Logger log = LoggerFactory.getLogger(DeliveryConfiguration.class);

    @Bean
    UUID deliveryWorkerId(DeliveryProperties properties) {
        UUID workerId = properties.getWorkerId() == null ? UUID.randomUUID() : properties.getWorkerId();
        log.info("Delivery workerId={}", workerId);
        return workerId;
    }
}
