package io.k48.fortyeightid.admin.internal;

import java.time.Duration;
import java.time.Period;
import java.time.temporal.TemporalAmount;

/** Time bucket of the traffic statistics, with the default window shown when none is given. */
enum TrafficGranularity {
    HOUR("hour", Duration.ofHours(24)),
    DAY("day", Period.ofDays(30)),
    WEEK("week", Period.ofWeeks(12)),
    MONTH("month", Period.ofDays(365));

    private final String sqlUnit;
    private final TemporalAmount defaultWindow;

    TrafficGranularity(String sqlUnit, TemporalAmount defaultWindow) {
        this.sqlUnit = sqlUnit;
        this.defaultWindow = defaultWindow;
    }

    String sqlUnit() {
        return sqlUnit;
    }

    TemporalAmount defaultWindow() {
        return defaultWindow;
    }
}
