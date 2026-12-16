package io.k48.fortyeightid.admin.internal;

import io.k48.fortyeightid.admin.DashboardQueryPort;
import io.k48.fortyeightid.audit.AuditLogRepository;
import io.k48.fortyeightid.identity.User;
import io.k48.fortyeightid.identity.UserQueryService;
import io.k48.fortyeightid.identity.UserStatus;
import io.k48.fortyeightid.shared.exception.UserNotFoundException;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.TextStyle;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.actuate.health.HealthEndpoint;
import org.springframework.boot.actuate.health.Status;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
class AdminDashboardService implements DashboardQueryPort {

    private final UserQueryService userQueryService;
    private final AuditLogRepository auditLogRepository;
    private final ObjectProvider<HealthEndpoint> healthEndpoint;

    DashboardMetricsResponse getDashboardMetrics() {
        // Get user counts by status
        long totalUsers = userQueryService.count();
        long activeUsers = userQueryService.countByStatus(UserStatus.ACTIVE);
        long pendingUsers = userQueryService.countByStatus(UserStatus.PENDING_ACTIVATION);
        long suspendedUsers = userQueryService.countByStatus(UserStatus.SUSPENDED);

        // Get active sessions count (users who logged in within last 24 hours)
        Instant last24Hours = Instant.now().minusSeconds(24 * 60 * 60);
        long activeSessions = auditLogRepository.countActiveSessionsSince(last24Hours);

        return new DashboardMetricsResponse(
                totalUsers,
                activeUsers,
                activeSessions,
                pendingUsers,
                suspendedUsers,
                systemHealth()
        );
    }

    /**
     * Overall application health from the actuator (database, Redis, mail):
     * UP is "operational", DOWN or OUT_OF_SERVICE is "down", anything else
     * (e.g. UNKNOWN) is "degraded".
     */
    String systemHealth() {
        var endpoint = healthEndpoint.getIfAvailable();
        if (endpoint == null) return "degraded";
        try {
            var status = endpoint.health().getStatus();
            if (Status.UP.equals(status)) return "operational";
            if (Status.DOWN.equals(status) || Status.OUT_OF_SERVICE.equals(status)) return "down";
            return "degraded";
        } catch (RuntimeException ex) {
            return "degraded";
        }
    }

    /** Day labels sent to the dashboard, always in English so the JVM locale cannot change them. */
    private static final List<DayOfWeek> WEEK = List.of(DayOfWeek.values());

    LoginActivityResponse getLoginActivity() {
        // Successful logins over the last 7 days, counted per UTC weekday.
        Instant sevenDaysAgo = Instant.now().minus(Duration.ofDays(7));
        Map<DayOfWeek, Long> dailyCounts = auditLogRepository.findLoginActivitySince(sevenDaysAgo).stream()
                .collect(Collectors.groupingBy(
                        audit -> LocalDate.ofInstant(audit.getCreatedAt(), ZoneOffset.UTC).getDayOfWeek(),
                        Collectors.counting()));

        var loginActivity = WEEK.stream()
                .map(day -> new LoginActivityData(
                        day.getDisplayName(TextStyle.SHORT, Locale.ENGLISH),
                        dailyCounts.getOrDefault(day, 0L)))
                .toList();

        return new LoginActivityResponse(loginActivity);
    }

    RecentActivityResponse getRecentActivity() {
        var activities = auditLogRepository.findRecentActivity(PageRequest.of(0, 10)).stream()
                .map(audit -> new RecentActivityData(
                        audit.getAction(),
                        audit.getUserId() != null ? audit.getUserId().toString() : "System",
                        audit.getIpAddress(),
                        audit.getCreatedAt()
                ))
                .toList();

        return new RecentActivityResponse(activities);
    }

    // --- DashboardQueryPort implementation ---

    @Override
    public DashboardSnapshot getDashboardSnapshot() {
        long totalUsers = userQueryService.count();
        long activeUsers = userQueryService.countByStatus(UserStatus.ACTIVE);
        long pendingUsers = userQueryService.countByStatus(UserStatus.PENDING_ACTIVATION);
        long suspendedUsers = userQueryService.countByStatus(UserStatus.SUSPENDED);
        long activeSessions = auditLogRepository.countActiveSessionsSince(
                Instant.now().minusSeconds(24 * 60 * 60));
        return new DashboardSnapshot(totalUsers, activeUsers, activeSessions, pendingUsers, suspendedUsers);
    }

    @Override
    public Page<User> listUsers(UserStatus status, String batch, String role, Pageable pageable) {
        return userQueryService.findAll(status, batch, role, pageable);
    }

    @Override
    public User getUser(UUID userId) {
        return userQueryService.findById(userId)
                .orElseThrow(() -> new UserNotFoundException("User not found: " + userId));
    }
}