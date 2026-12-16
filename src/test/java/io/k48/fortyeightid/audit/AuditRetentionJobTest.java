package io.k48.fortyeightid.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class AuditRetentionJobTest {

    private final AuditLogRepository repository = mock(AuditLogRepository.class);

    @Test
    void keepsEverythingWhenNoRetentionIsSet() {
        new AuditRetentionJob(repository, 0).deleteExpiredEntries();
        verifyNoInteractions(repository);
    }

    @Test
    void deletesEntriesOlderThanTheRetentionPeriod() {
        new AuditRetentionJob(repository, 365).deleteExpiredEntries();

        var cutoff = ArgumentCaptor.forClass(Instant.class);
        verify(repository).deleteOlderThan(cutoff.capture());
        var expected = Instant.now().minus(365, ChronoUnit.DAYS);
        assertThat(cutoff.getValue()).isBetween(expected.minusSeconds(5), expected.plusSeconds(5));
    }
}
