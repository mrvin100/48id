package io.k48.fortyeightid.admin.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.k48.fortyeightid.audit.AuditLogRepository;
import io.k48.fortyeightid.shared.exception.InvalidDateRangeException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TrafficStatsServiceTest {

    @Mock
    private AuditLogRepository auditLogRepository;

    @InjectMocks
    private TrafficStatsService trafficStatsService;

    private final Instant from = Instant.parse("2026-12-01T00:00:00Z");
    private final Instant to = Instant.parse("2026-12-03T00:00:00Z");

    @Test
    void getStats_shouldMapDatabaseAggregatesToChartSeries() {
        var operatorId = UUID.randomUUID();
        when(auditLogRepository.countApiCallsPerBucket("day", from, to)).thenReturn(List.of(
                new Object[] {Timestamp.valueOf(LocalDateTime.parse("2026-12-01T00:00:00")), 12L},
                new Object[] {LocalDateTime.parse("2026-12-02T00:00:00"), 5L}));
        when(auditLogRepository.countOperatorActionsPerUser(from, to)).thenReturn(List.<Object[]>of(
                new Object[] {operatorId, "K48-B1-3", 7L}));

        var stats = trafficStatsService.getStats(TrafficGranularity.DAY, from, to);

        assertThat(stats.callsOverTime()).containsExactly(
                new TrafficStatsResponse.CallsBucket(Instant.parse("2026-12-01T00:00:00Z"), 12),
                new TrafficStatsResponse.CallsBucket(Instant.parse("2026-12-02T00:00:00Z"), 5));
        assertThat(stats.activityByOperator()).containsExactly(
                new TrafficStatsResponse.OperatorActivity(operatorId, "K48-B1-3", 7));
        assertThat(stats.granularity()).isEqualTo(TrafficGranularity.DAY);
    }

    @Test
    void getStats_shouldUseTheSqlUnitOfTheGranularity() {
        trafficStatsService.getStats(TrafficGranularity.WEEK, from, to);

        verify(auditLogRepository).countApiCallsPerBucket(eq("week"), eq(from), eq(to));
    }

    @Test
    void getStats_shouldDefaultToAWindowEndingNow() {
        var stats = trafficStatsService.getStats(TrafficGranularity.HOUR, null, null);

        assertThat(Duration.between(stats.from(), stats.to())).isEqualTo(Duration.ofHours(24));
        var fromCaptor = ArgumentCaptor.forClass(Instant.class);
        verify(auditLogRepository).countApiCallsPerBucket(eq("hour"), fromCaptor.capture(), any());
        assertThat(fromCaptor.getValue()).isEqualTo(stats.from());
    }

    @Test
    void getStats_shouldRejectARangeWhereFromIsNotBeforeTo() {
        assertThatThrownBy(() -> trafficStatsService.getStats(TrafficGranularity.DAY, to, from))
                .isInstanceOf(InvalidDateRangeException.class);
        verifyNoInteractions(auditLogRepository);
    }
}
