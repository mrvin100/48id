package io.k48.fortyeightid.provisioning.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * One person added by an admin from the portal form, with the same fields as a CSV row.
 * {@code role} is STUDENT (default) or ADMIN; OPERATOR is earned through an operator account.
 */
record CreateUserRequest(
        @NotBlank String matricule,
        @NotBlank String email,
        @NotBlank String name,
        String phone,
        @NotBlank String batch,
        @NotBlank String specialization,
        @Pattern(regexp = "STUDENT|ADMIN", message = "role must be STUDENT or ADMIN") String role
) {

    String roleOrDefault() {
        return role == null || role.isBlank() ? "STUDENT" : role;
    }
}
