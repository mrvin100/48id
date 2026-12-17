package io.k48.fortyeightid.audit;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Deletes audit entries older than {@code fortyeightid.audit.retention-days},
 * once a day. The default is 365 days: a full academic year of login and
 * admin history for investigations, matching the 12-month traffic charts.
 * 0 keeps every entry.
 */
@Slf4j
@Component
class AuditRetentionJob {

    private final AuditLogRepository auditLogRepository;
    private final int retentionDays;

    AuditRetentionJob(AuditLogRepository auditLogRepository,
                      @Value("${fortyeightid.audit.retention-days:365}") int retentionDays) {
        this.auditLogRepository = auditLogRepository;
        this.retentionDays = retentionDays;
    }

    @Scheduled(cron = "${fortyeightid.cleanup.audit-cron:0 30 3 * * *}", zone = "UTC")
    @Transactional
    public void deleteExpiredEntries() {
        if (retentionDays <= 0) {
            return;
        }
        var before = Instant.now().minus(retentionDays, ChronoUnit.DAYS);
        int deleted = auditLogRepository.deleteOlderThan(before);
        log.info("Audit retention removed {} entries older than {} days", deleted, retentionDays);
    }
}
