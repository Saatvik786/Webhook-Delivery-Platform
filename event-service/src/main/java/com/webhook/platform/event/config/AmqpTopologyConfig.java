package com.webhook.platform.event.config;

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
    Queue eventSubscriptionsQueue() {
        return QueueBuilder.durable(AmqpNames.EVENT_SUBSCRIPTIONS_QUEUE).build();
    }

    @Bean
    Queue eventDeliveryStatusQueue() {
        return QueueBuilder.durable(AmqpNames.EVENT_DELIVERY_STATUS_QUEUE).build();
    }

    @Bean
    Queue eventRematchQueue() {
        return QueueBuilder.durable(AmqpNames.EVENT_REMATCH_QUEUE).build();
    }

    @Bean
    Queue eventRematchDelayQueue(EventProperties properties) {
        return QueueBuilder.durable(AmqpNames.EVENT_REMATCH_DELAY_QUEUE)
                .ttl(properties.getRematch().getDelayTtlMs())
                .deadLetterExchange(AmqpNames.TOPIC_EXCHANGE)
                .deadLetterRoutingKey(AmqpNames.EVENT_REMATCH)
                .build();
    }

    @Bean
    Binding bindSubscriptionWildcard(Queue eventSubscriptionsQueue, TopicExchange webhookTopicExchange) {
        return BindingBuilder.bind(eventSubscriptionsQueue).to(webhookTopicExchange).with("subscription.*");
    }

    @Bean
    Binding bindEndpointUpserted(Queue eventSubscriptionsQueue, TopicExchange webhookTopicExchange) {
        return BindingBuilder.bind(eventSubscriptionsQueue)
                .to(webhookTopicExchange)
                .with(AmqpNames.ENDPOINT_UPSERTED);
    }

    @Bean
    Binding bindEndpointDeleted(Queue eventSubscriptionsQueue, TopicExchange webhookTopicExchange) {
        return BindingBuilder.bind(eventSubscriptionsQueue)
                .to(webhookTopicExchange)
                .with(AmqpNames.ENDPOINT_DELETED);
    }

    @Bean
    Binding bindDeliverySucceeded(Queue eventDeliveryStatusQueue, TopicExchange webhookTopicExchange) {
        return BindingBuilder.bind(eventDeliveryStatusQueue)
                .to(webhookTopicExchange)
                .with(AmqpNames.DELIVERY_SUCCEEDED);
    }

    @Bean
    Binding bindDeliveryFailed(Queue eventDeliveryStatusQueue, TopicExchange webhookTopicExchange) {
        return BindingBuilder.bind(eventDeliveryStatusQueue)
                .to(webhookTopicExchange)
                .with(AmqpNames.DELIVERY_FAILED);
    }

    @Bean
    Binding bindDeliveryExhausted(Queue eventDeliveryStatusQueue, TopicExchange webhookTopicExchange) {
        return BindingBuilder.bind(eventDeliveryStatusQueue)
                .to(webhookTopicExchange)
                .with(AmqpNames.DELIVERY_EXHAUSTED);
    }

    @Bean
    Binding bindEventRematch(Queue eventRematchQueue, TopicExchange webhookTopicExchange) {
        return BindingBuilder.bind(eventRematchQueue).to(webhookTopicExchange).with(AmqpNames.EVENT_REMATCH);
    }
}
