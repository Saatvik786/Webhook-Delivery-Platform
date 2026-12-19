package com.webhook.platform.analytics.api;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

public record DateRange(LocalDate from, LocalDate to) {

    private static final int MAX_DAYS = 366;

    public static DateRange of(LocalDate from, LocalDate to) {
        LocalDate end = to == null ? LocalDate.now(ZoneOffset.UTC) : to;
        LocalDate start = from == null ? end.minusDays(6) : from;
        if (start.isAfter(end)) {
            throw AnalyticsExceptions.badRequest("from must be on or before to");
        }
        if (ChronoUnit.DAYS.between(start, end) > MAX_DAYS) {
            throw AnalyticsExceptions.badRequest("date range must be 366 days or fewer");
        }
        return new DateRange(start, end);
    }
}
