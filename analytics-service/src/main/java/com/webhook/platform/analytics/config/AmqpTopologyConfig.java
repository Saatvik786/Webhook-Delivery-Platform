package com.webhook.platform.analytics.config;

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
    Queue analyticsFactsQueue() {
        return QueueBuilder.durable(AmqpNames.ANALYTICS_FACTS_QUEUE).build();
    }

    @Bean
    Binding bindDeliverySucceeded(Queue analyticsFactsQueue, TopicExchange webhookTopicExchange) {
        return BindingBuilder.bind(analyticsFactsQueue).to(webhookTopicExchange).with(AmqpNames.DELIVERY_SUCCEEDED);
    }

    @Bean
    Binding bindDeliveryFailed(Queue analyticsFactsQueue, TopicExchange webhookTopicExchange) {
        return BindingBuilder.bind(analyticsFactsQueue).to(webhookTopicExchange).with(AmqpNames.DELIVERY_FAILED);
    }

    @Bean
    Binding bindDeliveryExhausted(Queue analyticsFactsQueue, TopicExchange webhookTopicExchange) {
        return BindingBuilder.bind(analyticsFactsQueue).to(webhookTopicExchange).with(AmqpNames.DELIVERY_EXHAUSTED);
    }
}
