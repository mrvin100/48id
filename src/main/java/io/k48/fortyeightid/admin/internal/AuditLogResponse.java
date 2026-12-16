package io.k48.fortyeightid.admin.internal;

import com.fasterxml.jackson.databind.JsonNode;
import io.k48.fortyeightid.audit.AuditOutcome;
import java.time.Instant;
import java.util.UUID;

record AuditLogResponse(
        UUID id,
        UUID userId,
        String userMatricule,
        String userName,
        String action,
        JsonNode details,
        AuditOutcome status,
        String ipAddress,
        String userAgent,
        Instant timestamp
) {
}
