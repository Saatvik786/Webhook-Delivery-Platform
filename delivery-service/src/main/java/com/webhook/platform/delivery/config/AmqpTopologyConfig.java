package com.webhook.platform.delivery.config;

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
    TopicExchange webhookSecretsExchange() {
        return new TopicExchange(AmqpNames.SECRETS_EXCHANGE, true, false);
    }

    @Bean
    TopicExchange webhookDlxExchange() {
        return new TopicExchange(AmqpNames.DLX_EXCHANGE, true, false);
    }

    @Bean
    Queue deliveryEndpointsQueue() {
        return QueueBuilder.durable(AmqpNames.DELIVERY_ENDPOINTS_QUEUE).build();
    }

    @Bean
    Queue deliverySecretsQueue() {
        return QueueBuilder.durable(AmqpNames.DELIVERY_SECRETS_QUEUE).build();
    }

    @Bean
    Queue deliveryWorkQueue() {
        return QueueBuilder.durable(AmqpNames.DELIVERY_WORK_QUEUE)
                .deadLetterExchange(AmqpNames.DLX_EXCHANGE)
                .deadLetterRoutingKey(AmqpNames.DELIVERY_POISON)
                .build();
    }

    @Bean
    Queue deliveryPoisonQueue() {
        return QueueBuilder.durable(AmqpNames.DELIVERY_POISON_QUEUE).build();
    }

    @Bean
    Queue deliveryRetry5sQueue() {
        return retryQueue(AmqpNames.DELIVERY_RETRY_5S_QUEUE, 5000);
    }

    @Bean
    Queue deliveryRetry30sQueue() {
        return retryQueue(AmqpNames.DELIVERY_RETRY_30S_QUEUE, 30_000);
    }

    @Bean
    Queue deliveryRetry2mQueue() {
        return retryQueue(AmqpNames.DELIVERY_RETRY_2M_QUEUE, 120_000);
    }

    @Bean
    Queue deliveryRetry10mQueue() {
        return retryQueue(AmqpNames.DELIVERY_RETRY_10M_QUEUE, 600_000);
    }

    @Bean
    Queue deliveryRetry30mQueue() {
        return retryQueue(AmqpNames.DELIVERY_RETRY_30M_QUEUE, 1_800_000);
    }

    @Bean
    Binding bindEndpointUpserted(Queue deliveryEndpointsQueue, TopicExchange webhookTopicExchange) {
        return BindingBuilder.bind(deliveryEndpointsQueue).to(webhookTopicExchange).with(AmqpNames.ENDPOINT_UPSERTED);
    }

    @Bean
    Binding bindEndpointDeleted(Queue deliveryEndpointsQueue, TopicExchange webhookTopicExchange) {
        return BindingBuilder.bind(deliveryEndpointsQueue).to(webhookTopicExchange).with(AmqpNames.ENDPOINT_DELETED);
    }

    @Bean
    Binding bindSecretProjected(Queue deliverySecretsQueue, TopicExchange webhookSecretsExchange) {
        return BindingBuilder.bind(deliverySecretsQueue)
                .to(webhookSecretsExchange)
                .with(AmqpNames.ENDPOINT_SECRET_PROJECTED);
    }

    @Bean
    Binding bindDeliveryRequested(Queue deliveryWorkQueue, TopicExchange webhookTopicExchange) {
        return BindingBuilder.bind(deliveryWorkQueue).to(webhookTopicExchange).with(AmqpNames.DELIVERY_REQUESTED);
    }

    @Bean
    Binding bindDeliveryReplay(Queue deliveryWorkQueue, TopicExchange webhookTopicExchange) {
        return BindingBuilder.bind(deliveryWorkQueue)
                .to(webhookTopicExchange)
                .with(AmqpNames.DELIVERY_REPLAY_REQUESTED);
    }

    @Bean
    Binding bindPoison(Queue deliveryPoisonQueue, TopicExchange webhookDlxExchange) {
        return BindingBuilder.bind(deliveryPoisonQueue).to(webhookDlxExchange).with(AmqpNames.DELIVERY_POISON);
    }

    private static Queue retryQueue(String name, int ttlMs) {
        return QueueBuilder.durable(name)
                .ttl(ttlMs)
                .deadLetterExchange("")
                .deadLetterRoutingKey(AmqpNames.DELIVERY_WORK_QUEUE)
                .build();
    }
}
