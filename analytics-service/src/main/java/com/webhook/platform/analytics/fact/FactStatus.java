package com.webhook.platform.analytics.fact;

import com.webhook.platform.common.amqp.AmqpNames;

public final class FactStatus {

    public static final String SUCCESS = "SUCCESS";
    public static final String FAILED = "FAILED";
    public static final String EXHAUSTED = "EXHAUSTED";

    private FactStatus() {
    }

    public static String fromType(String type) {
        if (type == null) {
            return null;
        }
        return switch (type) {
            case AmqpNames.DELIVERY_SUCCEEDED -> SUCCESS;
            case AmqpNames.DELIVERY_FAILED -> FAILED;
            case AmqpNames.DELIVERY_EXHAUSTED -> EXHAUSTED;
            default -> null;
        };
    }
}
