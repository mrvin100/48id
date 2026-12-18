package io.k48.fortyeightid.provisioning.internal;

import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Lets an admin add one person, as a student or an admin, without a CSV file. */
@RestController
@RequestMapping("${fortyeightid.api.prefix}/admin/users")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
class UserCreationController {

    private final UserCreationService userCreationService;

    @PostMapping
    ResponseEntity<CreatedUserResponse> createUser(@Valid @RequestBody CreateUserRequest request,
                                                   @AuthenticationPrincipal String adminId) {
        var created = userCreationService.create(request, UUID.fromString(adminId));
        // The response may carry a temporary password: never cache it.
        return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(CreatedUserResponse.from(created.user(), created.temporaryPassword()));
    }
}
