package io.k48.fortyeightid.admin.internal;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

record TrafficStatsResponse(
        TrafficGranularity granularity,
        Instant from,
        Instant to,
        List<CallsBucket> callsOverTime,
        List<OperatorActivity> activityByOperator) {

    record CallsBucket(Instant bucket, long count) {}

    record OperatorActivity(UUID userId, String matricule, long count) {}
}
