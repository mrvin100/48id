package io.k48.fortyeightid.operator.internal;

import io.k48.fortyeightid.audit.AuditLog;
import io.k48.fortyeightid.audit.AuditLogRepository;
import io.k48.fortyeightid.audit.AuditLogUtils;
import io.k48.fortyeightid.identity.UserQueryService;
import io.k48.fortyeightid.shared.exception.OperatorAccountNotFoundException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
class OperatorTrafficService {

    private final OperatorAccountRepository operatorAccountRepository;
    private final OperatorMembershipRepository operatorMembershipRepository;
    private final AuditLogRepository auditLogRepository;
    private final UserQueryService userQueryService;

    /**
     * Returns one page of traffic history for the given operator account: API calls made with
     * its key and actions of its members, newest first. Both lists use the same pageable.
     * Authorization (membership check) is done in the controller before calling this.
     */
    OperatorTrafficResponse getTrafficForAccount(UUID accountId, Pageable pageable) {
        var account = operatorAccountRepository.findById(accountId)
                .orElseThrow(() -> new OperatorAccountNotFoundException(
                        "Operator account not found: " + accountId));

        Page<OperatorTrafficResponse.ApiKeyCall> apiKeyCalls = Page.empty(pageable);
        if (account.getOwnedApiKeyId() != null) {
            var keyId = account.getOwnedApiKeyId().toString();
            var calls = auditLogRepository.findApiKeyUsageByKeyIdPaged(keyId, pageable);
            var callsPerHour = countCallsPerHour(keyId, calls);
            apiKeyCalls = calls.map(a -> new OperatorTrafficResponse.ApiKeyCall(
                    a.getCreatedAt(), a.getIpAddress(),
                    AuditLogUtils.extractField(a, "endpoint"),
                    AuditLogUtils.extractHttpMethod(a),
                    callsPerHour.getOrDefault(a.getCreatedAt().truncatedTo(ChronoUnit.HOURS), 0L)));
        }

        var memberIds = operatorMembershipRepository.findAllByOperatorAccountId(account.getId())
                .stream().map(OperatorMembership::getUserId).toList();

        Page<OperatorTrafficResponse.MemberAction> memberActions = Page.empty(pageable);
        if (!memberIds.isEmpty()) {
            var matriculeByUserId = userQueryService.findAllByIds(memberIds).entrySet().stream()
                    .collect(Collectors.toMap(Map.Entry::getKey, e -> e.getValue().getMatricule()));
            memberActions = auditLogRepository.findOperatorActionsByUserIdsPaged(memberIds, pageable)
                    .map(a -> new OperatorTrafficResponse.MemberAction(
                            a.getUserId(),
                            matriculeByUserId.getOrDefault(a.getUserId(), "unknown"),
                            a.getAction(), AuditLogUtils.extractField(a, "endpoint"),
                            AuditLogUtils.extractHttpMethod(a), a.getCreatedAt()));
        }

        return new OperatorTrafficResponse(apiKeyCalls, memberActions, Instant.now());
    }

    /**
     * Dashboard figures for one account: member counts by status, and the total
     * API calls made with its key and actions of its members.
     */
    OperatorDashboardResponse getDashboardForAccount(UUID accountId) {
        var account = operatorAccountRepository.findById(accountId)
                .orElseThrow(() -> new OperatorAccountNotFoundException(
                        "Operator account not found: " + accountId));
        var members = operatorMembershipRepository.findAllByOperatorAccountId(account.getId());
        var active = members.stream()
                .filter(m -> m.getStatus() == OperatorMemberStatus.ACTIVE).count();
        var one = PageRequest.of(0, 1);
        long apiKeyCalls = account.getOwnedApiKeyId() == null ? 0
                : auditLogRepository.findApiKeyUsageByKeyIdPaged(
                        account.getOwnedApiKeyId().toString(), one).getTotalElements();
        var memberIds = members.stream().map(OperatorMembership::getUserId).toList();
        long memberActions = memberIds.isEmpty() ? 0
                : auditLogRepository.findOperatorActionsByUserIdsPaged(memberIds, one).getTotalElements();
        return new OperatorDashboardResponse(
                members.size(), active, members.size() - active, apiKeyCalls, memberActions);
    }

    /** Calls per UTC hour, for the hours the page covers, counted by the database. */
    private Map<Instant, Long> countCallsPerHour(String keyId, Page<AuditLog> calls) {
        if (calls.isEmpty()) return Map.of();
        var newest = calls.getContent().getFirst().getCreatedAt();
        var oldest = calls.getContent().getLast().getCreatedAt();
        var from = oldest.truncatedTo(ChronoUnit.HOURS);
        var to = newest.truncatedTo(ChronoUnit.HOURS).plus(1, ChronoUnit.HOURS);
        return auditLogRepository.countApiKeyCallsPerHour(keyId, from, to).stream()
                .collect(Collectors.toMap(
                        row -> AuditLogUtils.toUtcInstant(row[0]),
                        row -> ((Number) row[1]).longValue()));
    }
}
