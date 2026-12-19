package com.webhook.platform.analytics.fact;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.webhook.platform.common.amqp.AmqpNames;

class FactStatusTest {

    @Test
    void mapsDeliveryOutcomesAndIgnoresOthers() {
        assertThat(FactStatus.fromType(AmqpNames.DELIVERY_SUCCEEDED)).isEqualTo(FactStatus.SUCCESS);
        assertThat(FactStatus.fromType(AmqpNames.DELIVERY_FAILED)).isEqualTo(FactStatus.FAILED);
        assertThat(FactStatus.fromType(AmqpNames.DELIVERY_EXHAUSTED)).isEqualTo(FactStatus.EXHAUSTED);
        assertThat(FactStatus.fromType(AmqpNames.TENANT_CREATED)).isNull();
        assertThat(FactStatus.fromType(null)).isNull();
    }
}
