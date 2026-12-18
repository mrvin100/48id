package io.k48.fortyeightid.provisioning.internal;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

/**
 * What an import did. {@code credentials} is present only for an import made without
 * welcome emails: one temporary password per account created, shown this once.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
record CsvImportResult(
        int imported,
        int failed,
        List<CsvRowError> errors,
        List<Credential> credentials) {

    CsvImportResult(int imported, int failed, List<CsvRowError> errors) {
        this(imported, failed, errors, null);
    }

    record Credential(int rowNumber, String matricule, String name, String email, String temporaryPassword) {}
}
