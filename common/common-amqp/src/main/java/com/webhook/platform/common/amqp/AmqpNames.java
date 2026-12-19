package com.webhook.platform.common.amqp;

public final class AmqpNames {

    public static final String TOPIC_EXCHANGE = "webhook.topic";
    public static final String SECRETS_EXCHANGE = "webhook.secrets";

    public static final String ENDPOINT_UPSERTED = "endpoint.upserted";
    public static final String ENDPOINT_DELETED = "endpoint.deleted";
    public static final String ENDPOINT_SECRET_PROJECTED = "endpoint.secret.projected";
    public static final String SUBSCRIPTION_UPSERTED = "subscription.upserted";
    public static final String SUBSCRIPTION_DELETED = "subscription.deleted";
    public static final String DELIVERY_REQUESTED = "delivery.requested";
    public static final String DELIVERY_REPLAY_REQUESTED = "delivery.replay.requested";
    public static final String DELIVERY_SUCCEEDED = "delivery.succeeded";
    public static final String DELIVERY_FAILED = "delivery.failed";
    public static final String DELIVERY_EXHAUSTED = "delivery.exhausted";
    public static final String EVENT_REMATCH = "event.rematch";

    public static final String EVENT_SUBSCRIPTIONS_QUEUE = "event.q.subscriptions";
    public static final String EVENT_DELIVERY_STATUS_QUEUE = "event.q.delivery-status";
    public static final String EVENT_REMATCH_QUEUE = "event.q.rematch";
    public static final String EVENT_REMATCH_DELAY_QUEUE = "event.q.rematch.delay";

    public static final String DLX_EXCHANGE = "webhook.dlx";
    public static final String DELIVERY_WAKEUP = "delivery.wakeup";
    public static final String DELIVERY_POISON = "delivery.poison";

    public static final String DELIVERY_ENDPOINTS_QUEUE = "delivery.q.endpoints";
    public static final String DELIVERY_SECRETS_QUEUE = "delivery.q.secrets";
    public static final String DELIVERY_WORK_QUEUE = "delivery.q.work";
    public static final String DELIVERY_POISON_QUEUE = "delivery.q.poison";
    public static final String DELIVERY_RETRY_5S_QUEUE = "delivery.q.retry.5s";
    public static final String DELIVERY_RETRY_30S_QUEUE = "delivery.q.retry.30s";
    public static final String DELIVERY_RETRY_2M_QUEUE = "delivery.q.retry.2m";
    public static final String DELIVERY_RETRY_10M_QUEUE = "delivery.q.retry.10m";
    public static final String DELIVERY_RETRY_30M_QUEUE = "delivery.q.retry.30m";

    public static final String TENANT_CREATED = "tenant.created";
    public static final String NOTIFICATION_ALERTS_QUEUE = "notification.q.alerts";
    public static final String ANALYTICS_FACTS_QUEUE = "analytics.q.facts";

    private AmqpNames() {
    }
}
