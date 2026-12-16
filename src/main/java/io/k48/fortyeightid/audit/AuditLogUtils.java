package io.k48.fortyeightid.audit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;

/**
 * Shared utility for extracting fields from AuditLog JSON details.
 */
@Slf4j
public final class AuditLogUtils {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private AuditLogUtils() {}

    /**
     * HTTP method of an operator action or API key call. Entries written before
     * Sprint 5 store it under "method"; newer ones under "httpMethod".
     */
    public static String extractHttpMethod(AuditLog auditLog) {
        var httpMethod = extractField(auditLog, "httpMethod");
        return httpMethod != null ? httpMethod : extractField(auditLog, "method");
    }

    /** The details as JSON, or null when absent or unreadable. */
    public static JsonNode detailsAsJson(AuditLog auditLog) {
        if (auditLog.getDetails() == null) return null;
        try {
            return MAPPER.readTree(auditLog.getDetails());
        } catch (Exception e) {
            log.debug("Failed to parse audit log details '{}': {}", auditLog.getDetails(), e.getMessage());
            return null;
        }
    }

    public static String extractField(AuditLog auditLog, String field) {
        try {
            var node = MAPPER.readTree(auditLog.getDetails());
            var value = node.get(field);
            return value != null ? value.asText() : null;
        } catch (Exception e) {
            log.debug("Failed to parse audit log details for field '{}', details='{}': {}",
                    field, auditLog.getDetails(), e.getMessage());
            return null;
        }
    }
}
