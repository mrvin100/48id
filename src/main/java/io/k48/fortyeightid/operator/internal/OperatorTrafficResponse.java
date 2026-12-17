package io.k48.fortyeightid.operator.internal;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Page;

record OperatorTrafficResponse(
        Page<ApiKeyCall> apiKeyCalls,
        Page<MemberAction> memberActions,
        Instant generatedAt) {

    record ApiKeyCall(Instant timestamp, String ip, String endpoint, String method, long totalInWindow) {}

    record MemberAction(UUID userId, String matricule, String action, String endpoint, String method,
            Instant timestamp) {}
}
