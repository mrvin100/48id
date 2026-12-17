package io.k48.fortyeightid.operator.internal;

import io.k48.fortyeightid.admin.TrafficQueryPort;
import io.k48.fortyeightid.audit.AuditLogRepository;
import io.k48.fortyeightid.audit.AuditLogUtils;
import io.k48.fortyeightid.identity.UserQueryService;
import io.k48.fortyeightid.shared.exception.OperatorAccountNotFoundException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
class AdminTrafficService implements TrafficQueryPort {

    private static final long SECONDS_24H = 24 * 60 * 60;

    private final OperatorAccountRepository operatorAccountRepository;
    private final OperatorMembershipRepository operatorMembershipRepository;
    private final AuditLogRepository auditLogRepository;
    private final UserQueryService userQueryService;

    // ── BE-11: aggregated traffic per account ─────────────────────────────────

    @Override
    public AggregatedTrafficView getAggregatedTraffic() {
        var accounts = operatorAccountRepository.findAll();
        var cutoff = Instant.now().minusSeconds(SECONDS_24H);

        var accountTraffics = accounts.stream().map(account -> {
            var apiKeyTraffic = buildApiKeyTraffic(account, cutoff);
            var memberActivity = buildMemberActivity(account, cutoff);
            return new AccountTraffic(account.getId(), account.getName(), apiKeyTraffic, memberActivity);
        }).toList();

        return new AggregatedTrafficView(accountTraffics, Instant.now());
    }

    private ApiKeyTraffic buildApiKeyTraffic(OperatorAccount account, Instant cutoff) {
        if (account.getOwnedApiKeyId() == null) {
            return new ApiKeyTraffic(0, 0, null);
        }
        var row = auditLogRepository
                .summarizeApiKeyUsage(account.getOwnedApiKeyId().toString(), cutoff).get(0);
        return new ApiKeyTraffic(asLong(row[0]), asLong(row[1]), asInstant(row[2]));
    }

    private MemberActivity buildMemberActivity(OperatorAccount account, Instant cutoff) {
        var memberIds = operatorMembershipRepository.findAllByOperatorAccountId(account.getId())
                .stream().map(OperatorMembership::getUserId).toList();
        if (memberIds.isEmpty()) {
            return new MemberActivity(0, 0, null);
        }
        var row = auditLogRepository.summarizeOperatorActions(memberIds, cutoff).get(0);
        return new MemberActivity(asLong(row[0]), asLong(row[1]), asInstant(row[2]));
    }

    private static long asLong(Object value) {
        return value == null ? 0L : ((Number) value).longValue();
    }

    private static Instant asInstant(Object value) {
        return value == null ? null : AuditLogUtils.toUtcInstant(value);
    }

    // ── BE-12: detailed traffic for one account ───────────────────────────────

    @Override
    public AccountTrafficView getAccountTrafficDetail(UUID accountId, Pageable pageable) {
        var account = operatorAccountRepository.findById(accountId)
                .orElseThrow(() -> new OperatorAccountNotFoundException("Operator account not found: " + accountId));

        Page<ApiKeyCall> apiKeyCalls = Page.empty(pageable);
        if (account.getOwnedApiKeyId() != null) {
            apiKeyCalls = auditLogRepository
                    .findApiKeyUsageByKeyIdPaged(account.getOwnedApiKeyId().toString(), pageable)
                    .map(a -> new ApiKeyCall(a.getCreatedAt(), a.getIpAddress(),
                            AuditLogUtils.extractField(a, "endpoint"),
                            AuditLogUtils.extractHttpMethod(a)));
        }

        var memberIds = operatorMembershipRepository.findAllByOperatorAccountId(accountId)
                .stream().map(OperatorMembership::getUserId).toList();

        var matriculeByUserId = memberIds.stream().collect(Collectors.toMap(
                Function.identity(),
                id -> userQueryService.findById(id).map(u -> u.getMatricule()).orElse("unknown")));

        Page<MemberAction> memberActions = Page.empty(pageable);
        if (!memberIds.isEmpty()) {
            memberActions = auditLogRepository
                    .findOperatorActionsByUserIdsPaged(memberIds, pageable)
                    .map(a -> new MemberAction(a.getUserId(),
                            matriculeByUserId.getOrDefault(a.getUserId(), "unknown"),
                            a.getAction(), AuditLogUtils.extractField(a, "endpoint"),
                            AuditLogUtils.extractHttpMethod(a), a.getCreatedAt()));
        }

        return new AccountTrafficView(account.getId(), account.getName(), apiKeyCalls, memberActions);
    }
}
