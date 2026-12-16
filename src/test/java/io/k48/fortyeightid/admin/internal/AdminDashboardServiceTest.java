package io.k48.fortyeightid.admin.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import io.k48.fortyeightid.audit.AuditLog;
import io.k48.fortyeightid.audit.AuditLogRepository;
import io.k48.fortyeightid.identity.UserQueryService;
import io.k48.fortyeightid.identity.UserStatus;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;

@ExtendWith(MockitoExtension.class)
class AdminDashboardServiceTest {

    @Mock
    private UserQueryService userQueryService;

    @Mock
    private AuditLogRepository auditLogRepository;

    @Mock
    private org.springframework.beans.factory.ObjectProvider<org.springframework.boot.actuate.health.HealthEndpoint> healthEndpoint;

    @Mock
    private org.springframework.boot.actuate.health.HealthEndpoint endpoint;

    @InjectMocks
    private AdminDashboardService service;

    @Test
    void metricsCountUsersByStatusAndRecentSessions() {
        when(userQueryService.count()).thenReturn(10L);
        when(userQueryService.countByStatus(UserStatus.ACTIVE)).thenReturn(7L);
        when(userQueryService.countByStatus(UserStatus.PENDING_ACTIVATION)).thenReturn(2L);
        when(userQueryService.countByStatus(UserStatus.SUSPENDED)).thenReturn(1L);
        when(auditLogRepository.countActiveSessionsSince(any(Instant.class))).thenReturn(4L);

        var metrics = service.getDashboardMetrics();

        assertThat(metrics.totalUsers()).isEqualTo(10);
        assertThat(metrics.activeUsers()).isEqualTo(7);
        assertThat(metrics.pendingActivations()).isEqualTo(2);
        assertThat(metrics.suspendedUsers()).isEqualTo(1);
        assertThat(metrics.activeSessions()).isEqualTo(4);
    }

    @Test
    void systemHealthFollowsTheActuatorStatus() {
        when(healthEndpoint.getIfAvailable()).thenReturn(endpoint);
        when(endpoint.health()).thenReturn(org.springframework.boot.actuate.health.Health.up().build());
        assertThat(service.systemHealth()).isEqualTo("operational");

        when(endpoint.health()).thenReturn(org.springframework.boot.actuate.health.Health.down().build());
        assertThat(service.systemHealth()).isEqualTo("down");

        when(endpoint.health()).thenReturn(org.springframework.boot.actuate.health.Health.unknown().build());
        assertThat(service.systemHealth()).isEqualTo("degraded");
    }

    @Test
    void loginActivityUsesEnglishDayLabelsWhateverTheJvmLocale() {
        // 2026-12-14 is a Monday.
        var monday = Instant.parse("2026-12-14T10:00:00Z");
        when(auditLogRepository.findLoginActivitySince(any(Instant.class))).thenReturn(List.of(
                AuditLog.builder().action("LOGIN_SUCCESS").createdAt(monday).build(),
                AuditLog.builder().action("LOGIN_SUCCESS").createdAt(monday.plus(1, ChronoUnit.HOURS)).build(),
                AuditLog.builder().action("LOGIN_SUCCESS").createdAt(monday.plus(2, ChronoUnit.DAYS)).build()));

        var previous = Locale.getDefault();
        Locale.setDefault(Locale.FRANCE);
        try {
            var days = service.getLoginActivity().data();

            assertThat(days).extracting(LoginActivityData::day)
                    .containsExactly("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun");
            assertThat(days.get(0).logins()).isEqualTo(2L);
            assertThat(days.get(2).logins()).isEqualTo(1L);
            assertThat(days.get(1).logins()).isZero();
        } finally {
            Locale.setDefault(previous);
        }
    }

    @Test
    void recentActivityShowsSystemForEventsWithoutAUser() {
        var userId = UUID.randomUUID();
        when(auditLogRepository.findRecentActivity(any(Pageable.class))).thenReturn(List.of(
                AuditLog.builder().action("LOGIN_SUCCESS").userId(userId).createdAt(Instant.now()).build(),
                AuditLog.builder().action("CSV_IMPORT").createdAt(Instant.now()).build()));

        var activities = service.getRecentActivity().activities();

        assertThat(activities).hasSize(2);
        assertThat(activities.get(0).user()).isEqualTo(userId.toString());
        assertThat(activities.get(1).user()).isEqualTo("System");
    }
}
