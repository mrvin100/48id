package io.k48.fortyeightid.provisioning.internal;

import io.k48.fortyeightid.identity.User;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** The account created from the form. */
record CreatedUserResponse(
        UUID id,
        String matricule,
        String email,
        String name,
        String batch,
        String specialization,
        String status,
        Set<String> roles
) {

    static CreatedUserResponse from(User user) {
        return new CreatedUserResponse(
                user.getId(),
                user.getMatricule(),
                user.getEmail(),
                user.getName(),
                user.getBatch(),
                user.getSpecialization(),
                user.getStatus().name(),
                user.getRoles().stream().map(r -> r.getName()).collect(Collectors.toSet()));
    }
}
