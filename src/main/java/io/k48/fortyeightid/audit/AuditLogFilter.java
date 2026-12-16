package io.k48.fortyeightid.audit;

import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

/**
 * Filters for audit log searches. Every field is optional; {@code scopeUserIds}, when set,
 * restricts results to those users (an empty collection matches nothing).
 */
public record AuditLogFilter(
        String action,
        UUID userId,
        Collection<UUID> scopeUserIds,
        Instant from,
        Instant to,
        AuditOutcome outcome) {

    Specification<AuditLog> toSpecification() {
        return (root, query, cb) -> {
            var predicates = new ArrayList<Predicate>();
            if (action != null && !action.isBlank()) predicates.add(cb.equal(root.get("action"), action));
            if (userId != null) predicates.add(cb.equal(root.get("userId"), userId));
            if (scopeUserIds != null) {
                predicates.add(scopeUserIds.isEmpty() ? cb.disjunction() : root.get("userId").in(scopeUserIds));
            }
            if (from != null) predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from));
            if (to != null) predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), to));
            if (outcome != null) predicates.add(cb.equal(root.get("outcome"), outcome));
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
