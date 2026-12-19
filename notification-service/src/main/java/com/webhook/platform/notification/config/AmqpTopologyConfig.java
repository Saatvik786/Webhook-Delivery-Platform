package com.webhook.platform.notification.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.webhook.platform.common.amqp.AmqpNames;

@Configuration
public class AmqpTopologyConfig {

    @Bean
    @ConditionalOnMissingBean
    RabbitAdmin rabbitAdmin(ConnectionFactory connectionFactory) {
        return new RabbitAdmin(connectionFactory);
    }

    @Bean
    TopicExchange webhookTopicExchange() {
        return new TopicExchange(AmqpNames.TOPIC_EXCHANGE, true, false);
    }

    @Bean
    Queue notificationAlertsQueue() {
        return QueueBuilder.durable(AmqpNames.NOTIFICATION_ALERTS_QUEUE).build();
    }

    @Bean
    Binding bindDeliveryExhausted(Queue notificationAlertsQueue, TopicExchange webhookTopicExchange) {
        return BindingBuilder.bind(notificationAlertsQueue)
                .to(webhookTopicExchange)
                .with(AmqpNames.DELIVERY_EXHAUSTED);
    }

    @Bean
    Binding bindTenantCreated(Queue notificationAlertsQueue, TopicExchange webhookTopicExchange) {
        return BindingBuilder.bind(notificationAlertsQueue).to(webhookTopicExchange).with(AmqpNames.TENANT_CREATED);
    }
}
