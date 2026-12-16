package io.k48.fortyeightid.operator.internal;

import io.k48.fortyeightid.audit.AuditLogRepository;
import io.k48.fortyeightid.audit.AuditLogUtils;
import io.k48.fortyeightid.identity.UserQueryService;
import io.k48.fortyeightid.shared.exception.OperatorAccountNotFoundException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Resolves the list of 48ID users who have authenticated externally via a specific
 * operator account's API key (i.e., API consumers of that operator's platform).
 *
 * Data source: audit_log entries with action = 'API_KEY_USED' and details->>'keyId'
 * matching the account's owned API key ID, aggregated per user in the database.
 *
 * Each consumer record includes:
 * - Matricule, email, batch, status — from user profile
 * - Total API calls via this key — aggregated from audit log
 * - First seen / Last seen timestamps
 */
@Slf4j
@Service
@RequiredArgsConstructor
class OperatorApiConsumerService {

    private final OperatorAccountRepository operatorAccountRepository;
    private final AuditLogRepository auditLogRepository;
    private final UserQueryService userQueryService;

    record ApiConsumerSummary(
            UUID userId,
            String matricule,
            String email,
            String name,
            String batch,
            String status,
            long totalCalls,
            Instant firstSeen,
            Instant lastSeen
    ) {}

    @Transactional(readOnly = true)
    Page<ApiConsumerSummary> listApiConsumers(UUID accountId, Pageable pageable) {
        var account = operatorAccountRepository.findById(accountId)
                .orElseThrow(() -> new OperatorAccountNotFoundException(
                        "Operator account not found: " + accountId));

        if (account.getOwnedApiKeyId() == null) {
            return Page.empty(pageable);
        }

        // Aggregate in the database: one row per consumer, already sorted and paged.
        var unsorted = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        var rows = auditLogRepository.summarizeApiKeyConsumers(
                account.getOwnedApiKeyId().toString(), unsorted);

        List<ApiConsumerSummary> summaries = new ArrayList<>();
        for (Object[] row : rows.getContent()) {
            UUID userId = row[0] instanceof UUID uuid ? uuid : UUID.fromString(row[0].toString());
            long totalCalls = ((Number) row[1]).longValue();
            Instant firstSeen = AuditLogUtils.toUtcInstant(row[2]);
            Instant lastSeen = AuditLogUtils.toUtcInstant(row[3]);
            userQueryService.findById(userId).ifPresent(user -> summaries.add(new ApiConsumerSummary(
                    userId,
                    user.getMatricule(),
                    user.getEmail(),
                    user.getName(),
                    user.getBatch(),
                    user.getStatus().name(),
                    totalCalls,
                    firstSeen,
                    lastSeen
            )));
        }

        return new PageImpl<>(summaries, pageable, rows.getTotalElements());
    }
}
