package io.k48.fortyeightid.admin.internal;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.UUID;

record AuditLogResponse(
        UUID id,
        UUID userId,
        String action,
        JsonNode details,
        String ipAddress,
        String userAgent,
        Instant timestamp
) {
}
