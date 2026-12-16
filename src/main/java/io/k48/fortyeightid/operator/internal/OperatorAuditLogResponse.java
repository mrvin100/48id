package io.k48.fortyeightid.operator.internal;

import io.k48.fortyeightid.audit.AuditOutcome;
import java.time.Instant;
import java.util.UUID;

record OperatorAuditLogResponse(
        UUID id,
        UUID userId,
        String userMatricule,
        String userName,
        String action,
        AuditOutcome status,
        String ipAddress,
        String userAgent,
        Instant timestamp
) {}
