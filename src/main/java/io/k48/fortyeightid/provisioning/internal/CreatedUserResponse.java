package io.k48.fortyeightid.provisioning.internal;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.k48.fortyeightid.identity.User;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * The account created from the form. {@code temporaryPassword} is present only when the
 * admin chose not to send the welcome email, so they can hand it over themselves.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
record CreatedUserResponse(
        UUID id,
        String matricule,
        String email,
        String name,
        String batch,
        String specialization,
        String status,
        Set<String> roles,
        String temporaryPassword
) {

    static CreatedUserResponse from(User user) {
        return from(user, null);
    }

    static CreatedUserResponse from(User user, String temporaryPassword) {
        return new CreatedUserResponse(
                user.getId(),
                user.getMatricule(),
                user.getEmail(),
                user.getName(),
                user.getBatch(),
                user.getSpecialization(),
                user.getStatus().name(),
                user.getRoles().stream().map(r -> r.getName()).collect(Collectors.toSet()),
                temporaryPassword);
    }
}
