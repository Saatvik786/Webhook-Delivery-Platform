package com.webhook.platform.analytics.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class DateRangeTest {

    @Test
    void defaultsToLastSevenUtcDays() {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        DateRange range = DateRange.of(null, null);
        assertThat(range.to()).isEqualTo(today);
        assertThat(range.from()).isEqualTo(today.minusDays(6));
    }

    @Test
    void rejectsInvertedAndHugeRanges() {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        assertThatThrownBy(() -> DateRange.of(today, today.minusDays(1)))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("from must be on or before to");
        assertThatThrownBy(() -> DateRange.of(today.minusDays(400), today))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("366 days");
    }
}
