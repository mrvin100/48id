package io.k48.fortyeightid.admin.internal;

import io.k48.fortyeightid.audit.AuditLog;
import io.k48.fortyeightid.audit.AuditLogFilter;
import io.k48.fortyeightid.audit.AuditLogRepository;
import io.k48.fortyeightid.audit.AuditLogUtils;
import io.k48.fortyeightid.audit.AuditOutcome;
import io.k48.fortyeightid.identity.User;
import io.k48.fortyeightid.identity.UserQueryService;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${fortyeightid.api.prefix}/admin/audit-log")
@PreAuthorize("hasRole('ADMIN') or hasRole('OPERATOR')")
@RequiredArgsConstructor
class AdminAuditController {

    private final AuditLogRepository auditLogRepository;
    private final UserQueryService userQueryService;

    /**
     * Filters: {@code action} (or its older name {@code eventType}), {@code userId},
     * {@code matricule}, {@code from}, {@code to} and {@code status} (SUCCESS, FAILURE, ERROR).
     * An unknown matricule, or one that does not match {@code userId}, returns an empty page.
     */
    @GetMapping
    ResponseEntity<Page<AuditLogResponse>> getAuditLog(
            @RequestParam(required = false) UUID userId,
            @RequestParam(required = false) String matricule,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String eventType,
            @RequestParam(required = false) AuditOutcome status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @PageableDefault(size = 20) Pageable pageable) {

        var effectiveUserId = userId;
        if (matricule != null && !matricule.isBlank()) {
            var byMatricule = userQueryService.findByMatricule(matricule).map(User::getId);
            if (byMatricule.isEmpty() || (userId != null && !userId.equals(byMatricule.get()))) {
                return ResponseEntity.ok(Page.empty(pageable));
            }
            effectiveUserId = byMatricule.get();
        }

        var filter = new AuditLogFilter(
                action != null ? action : eventType, effectiveUserId, null, from, to, status);
        return ResponseEntity.ok(auditLogRepository.search(filter, pageable).map(this::toResponse));
    }

    @GetMapping("/login-history")
    ResponseEntity<Page<AuditLogResponse>> getLoginHistory(
            @RequestParam UUID userId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @PageableDefault(size = 20) Pageable pageable) {

        var auditPage = auditLogRepository.findLoginHistory(userId, from, to, pageable);

        var responsePage = auditPage.map(this::toResponse);

        return ResponseEntity.ok(responsePage);
    }

    private AuditLogResponse toResponse(AuditLog audit) {
        return new AuditLogResponse(
                audit.getId(),
                audit.getUserId(),
                audit.getAction(),
                AuditLogUtils.detailsAsJson(audit),
                audit.getOutcome(),
                audit.getIpAddress(),
                audit.getUserAgent(),
                audit.getCreatedAt()
        );
    }
}
