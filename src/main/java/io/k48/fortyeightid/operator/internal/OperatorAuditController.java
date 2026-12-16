package io.k48.fortyeightid.operator.internal;

import io.k48.fortyeightid.audit.AuditLog;
import io.k48.fortyeightid.audit.AuditLogFilter;
import io.k48.fortyeightid.audit.AuditLogRepository;
import io.k48.fortyeightid.audit.AuditOutcome;
import io.k48.fortyeightid.identity.User;
import io.k48.fortyeightid.identity.UserQueryService;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${fortyeightid.api.prefix}/operator/audit-log")
@PreAuthorize("hasRole('OPERATOR')")
@RequiredArgsConstructor
class OperatorAuditController {

    private final AuditLogRepository auditLogRepository;
    private final UserQueryService userQueryService;
    private final OperatorAccountService operatorAccountService;

    /**
     * Returns the audit log of the active members of the given operator account only.
     * Caller must be an active member of that account. Same filters as the admin audit log:
     * {@code action} (or {@code eventType}), {@code userId}, {@code matricule}, {@code from},
     * {@code to}, {@code status}. A user or matricule outside the account returns an empty page.
     */
    @GetMapping
    ResponseEntity<Page<OperatorAuditLogResponse>> getAuditLog(
            @RequestParam UUID accountId,
            @RequestParam(required = false) UUID userId,
            @RequestParam(required = false) String matricule,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String eventType,
            @RequestParam(required = false) AuditOutcome status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @PageableDefault(size = 20) Pageable pageable,
            @AuthenticationPrincipal String callerId) {

        // Verify caller is a member of this account
        operatorAccountService.requireActiveMember(accountId, UUID.fromString(callerId));

        // Scope to member user IDs of this account
        List<UUID> memberIds = operatorAccountService.listMembers(accountId).stream()
                .filter(m -> m.getStatus() == OperatorMemberStatus.ACTIVE)
                .map(OperatorMembership::getUserId)
                .toList();

        var effectiveUserId = userId;
        if (matricule != null && !matricule.isBlank()) {
            var byMatricule = userQueryService.findByMatricule(matricule).map(User::getId);
            if (byMatricule.isEmpty() || (userId != null && !userId.equals(byMatricule.get()))) {
                return ResponseEntity.ok(Page.empty(pageable));
            }
            effectiveUserId = byMatricule.get();
        }
        if (effectiveUserId != null && !memberIds.contains(effectiveUserId)) {
            return ResponseEntity.ok(Page.empty(pageable));
        }

        var filter = new AuditLogFilter(
                action != null ? action : eventType, effectiveUserId, memberIds, from, to, status);
        return ResponseEntity.ok(withUsers(auditLogRepository.search(filter, pageable)));
    }

    /** Maps a page of entries, resolving every user of the page in one query. */
    private Page<OperatorAuditLogResponse> withUsers(Page<AuditLog> page) {
        var userIds = page.getContent().stream()
                .map(AuditLog::getUserId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        var users = userQueryService.findAllByIds(userIds);
        return page.map(audit -> toResponse(audit, audit.getUserId() == null ? null : users.get(audit.getUserId())));
    }

    private OperatorAuditLogResponse toResponse(AuditLog audit, User user) {
        return new OperatorAuditLogResponse(
                audit.getId(),
                audit.getUserId(),
                user != null ? user.getMatricule() : null,
                user != null ? user.getName() : null,
                audit.getAction(),
                audit.getOutcome(),
                audit.getIpAddress(),
                audit.getUserAgent(),
                audit.getCreatedAt()
        );
    }
}
