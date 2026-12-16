package io.k48.fortyeightid.admin.internal;

import io.k48.fortyeightid.audit.AuditLogRepository;
import io.k48.fortyeightid.shared.exception.InvalidDateRangeException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Chart-ready traffic statistics. Grouping is done by the database: callsOverTime counts
 * API key calls per bucket, activityByOperator counts operator actions per operator.
 */
@Service
@RequiredArgsConstructor
class TrafficStatsService {

    private final AuditLogRepository auditLogRepository;

    @Transactional(readOnly = true)
    TrafficStatsResponse getStats(TrafficGranularity granularity, Instant from, Instant to) {
        var end = to != null ? to : Instant.now();
        var start = from != null ? from : end.atOffset(ZoneOffset.UTC).minus(granularity.defaultWindow()).toInstant();
        if (!start.isBefore(end)) {
            throw new InvalidDateRangeException("'from' must be before 'to'");
        }

        var callsOverTime = auditLogRepository.countApiCallsPerBucket(granularity.sqlUnit(), start, end).stream()
                .map(row -> new TrafficStatsResponse.CallsBucket(toUtcInstant(row[0]), ((Number) row[1]).longValue()))
                .toList();

        var activityByOperator = auditLogRepository.countOperatorActionsPerUser(start, end).stream()
                .map(row -> new TrafficStatsResponse.OperatorActivity(
                        toUuid(row[0]), (String) row[1], ((Number) row[2]).longValue()))
                .toList();

        return new TrafficStatsResponse(granularity, start, end, callsOverTime, activityByOperator);
    }

    /** date_trunc(... AT TIME ZONE 'UTC') yields a timestamp without zone that holds UTC time. */
    private static Instant toUtcInstant(Object value) {
        return switch (value) {
            case Instant instant -> instant;
            case OffsetDateTime offsetDateTime -> offsetDateTime.toInstant();
            case LocalDateTime localDateTime -> localDateTime.toInstant(ZoneOffset.UTC);
            case Timestamp timestamp -> timestamp.toLocalDateTime().toInstant(ZoneOffset.UTC);
            default -> throw new IllegalStateException("Unexpected bucket type: " + value.getClass());
        };
    }

    private static UUID toUuid(Object value) {
        return value instanceof UUID uuid ? uuid : UUID.fromString(value.toString());
    }
}
