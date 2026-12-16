package io.k48.fortyeightid.admin.internal;

import io.k48.fortyeightid.admin.TrafficQueryPort;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${fortyeightid.api.prefix}/admin")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
class AdminDashboardController {

    private final AdminDashboardService adminDashboardService;
    private final TrafficQueryPort trafficQueryPort;
    private final TrafficStatsService trafficStatsService;

    @GetMapping("/dashboard/metrics")
    ResponseEntity<DashboardMetricsResponse> getDashboardMetrics() {
        return ResponseEntity.ok(adminDashboardService.getDashboardMetrics());
    }

    @GetMapping("/dashboard/login-activity")
    ResponseEntity<LoginActivityResponse> getLoginActivity() {
        return ResponseEntity.ok(adminDashboardService.getLoginActivity());
    }

    @GetMapping("/dashboard/recent-activity")
    ResponseEntity<RecentActivityResponse> getRecentActivity() {
        return ResponseEntity.ok(adminDashboardService.getRecentActivity());
    }

    @GetMapping("/dashboard/traffic")
    ResponseEntity<TrafficQueryPort.AggregatedTrafficView> getAggregatedTraffic() {
        return ResponseEntity.ok(trafficQueryPort.getAggregatedTraffic());
    }

    /**
     * Chart-ready traffic: API calls per time bucket and operator actions per operator.
     * {@code from}/{@code to} default to a window that fits the granularity (24 hours for
     * HOUR, 30 days for DAY, 12 weeks for WEEK, 365 days for MONTH) ending now.
     */
    @GetMapping("/traffic/stats")
    ResponseEntity<TrafficStatsResponse> getTrafficStats(
            @RequestParam(defaultValue = "DAY") TrafficGranularity granularity,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        return ResponseEntity.ok(trafficStatsService.getStats(granularity, from, to));
    }
}
