package io.k48.fortyeightid.audit;

import static org.assertj.core.api.Assertions.assertThat;

import io.k48.fortyeightid.TestcontainersConfiguration;
import io.k48.fortyeightid.shared.config.JpaAuditingConfig;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({TestcontainersConfiguration.class, JpaAuditingConfig.class})
class AuditLogRepositoryTest {

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final UUID operatorA = UUID.randomUUID();
    private final UUID operatorB = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        auditLogRepository.deleteAll();
        // audit_log.user_id references users(id), so the operators must exist.
        insertUser(operatorA, "K48-B1-1");
        insertUser(operatorB, "K48-B1-2");
        auditLogRepository.saveAll(List.of(
                entry(null, "API_KEY_USED", "{}", AuditOutcome.SUCCESS, "2026-12-01T09:10:00Z"),
                entry(null, "API_KEY_USED", "{}", AuditOutcome.SUCCESS, "2026-12-01T09:50:00Z"),
                entry(null, "API_KEY_USED", "{}", AuditOutcome.SUCCESS, "2026-12-02T23:59:00Z"),
                entry(operatorA, "OPERATOR_ACTION", "{\"matricule\":\"K48-B1-1\"}", AuditOutcome.SUCCESS, "2026-12-01T10:00:00Z"),
                entry(operatorA, "OPERATOR_ACTION", "{\"matricule\":\"K48-B1-1\"}", AuditOutcome.FAILURE, "2026-12-01T11:00:00Z"),
                entry(operatorB, "OPERATOR_ACTION", "{\"matricule\":\"K48-B1-2\"}", AuditOutcome.ERROR, "2026-12-02T10:00:00Z"),
                entry(operatorB, "LOGIN_FAILED", "{}", AuditOutcome.FAILURE, "2026-12-05T10:00:00Z")));
    }

    @Test
    void countApiCallsPerBucket_shouldGroupApiCallsByUtcDay() {
        var rows = auditLogRepository.countApiCallsPerBucket(
                "day", Instant.parse("2026-12-01T00:00:00Z"), Instant.parse("2026-12-03T00:00:00Z"));

        assertThat(rows).hasSize(2);
        assertThat(toInstant(rows.get(0)[0])).isEqualTo(Instant.parse("2026-12-01T00:00:00Z"));
        assertThat(((Number) rows.get(0)[1]).longValue()).isEqualTo(2);
        assertThat(toInstant(rows.get(1)[0])).isEqualTo(Instant.parse("2026-12-02T00:00:00Z"));
        assertThat(((Number) rows.get(1)[1]).longValue()).isEqualTo(1);
    }

    @Test
    void countOperatorActionsPerUser_shouldRankOperatorsByActivity() {
        var rows = auditLogRepository.countOperatorActionsPerUser(
                Instant.parse("2026-12-01T00:00:00Z"), Instant.parse("2026-12-03T00:00:00Z"));

        assertThat(rows).hasSize(2);
        assertThat(rows.get(0)[0].toString()).isEqualTo(operatorA.toString());
        assertThat(rows.get(0)[1]).isEqualTo("K48-B1-1");
        assertThat(((Number) rows.get(0)[2]).longValue()).isEqualTo(2);
    }

    @Test
    void search_shouldCombineActionUserStatusAndPeriod() {
        var filter = new AuditLogFilter("OPERATOR_ACTION", operatorA, null,
                Instant.parse("2026-12-01T00:00:00Z"), Instant.parse("2026-12-02T00:00:00Z"), AuditOutcome.FAILURE);

        var page = auditLogRepository.search(filter, PageRequest.of(0, 20));

        assertThat(page.getContent()).singleElement()
                .satisfies(e -> assertThat(e.getOutcome()).isEqualTo(AuditOutcome.FAILURE));
    }

    @Test
    void search_shouldRestrictToScopeUsers_andMatchNothingForAnEmptyScope() {
        var scoped = auditLogRepository.search(
                new AuditLogFilter(null, null, List.of(operatorB), null, null, null), PageRequest.of(0, 20));
        var empty = auditLogRepository.search(
                new AuditLogFilter(null, null, List.of(), null, null, null), PageRequest.of(0, 20));

        assertThat(scoped.getContent()).allSatisfy(e -> assertThat(e.getUserId()).isEqualTo(operatorB));
        assertThat(scoped.getTotalElements()).isEqualTo(2);
        assertThat(empty.getContent()).isEmpty();
    }

    private void insertUser(UUID id, String matricule) {
        jdbcTemplate.update(
                "INSERT INTO users (id, matricule, email, name, password_hash, status) VALUES (?, ?, ?, ?, ?, 'ACTIVE')",
                id, matricule, id + "@k48.test", "Operator " + matricule, "$2a$10$hash");
    }

    private static AuditLog entry(UUID userId, String action, String details, AuditOutcome outcome, String at) {
        return AuditLog.builder().userId(userId).action(action).details(details)
                .outcome(outcome).createdAt(Instant.parse(at)).build();
    }

    private static Instant toInstant(Object value) {
        return value instanceof LocalDateTime ldt ? ldt.toInstant(ZoneOffset.UTC)
                : value instanceof java.sql.Timestamp ts ? ts.toLocalDateTime().toInstant(ZoneOffset.UTC)
                : (Instant) value;
    }
}
