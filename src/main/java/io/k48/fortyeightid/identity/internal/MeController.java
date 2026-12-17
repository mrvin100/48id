package io.k48.fortyeightid.identity.internal;

import io.k48.fortyeightid.identity.UserQueryService;
import io.k48.fortyeightid.shared.exception.UserNotFoundException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Current user", description = "The signed-in user's own profile, read with their access token")
@SecurityRequirement(name = "bearer-jwt")
@RestController
@RequestMapping("${fortyeightid.api.prefix}/me")
@RequiredArgsConstructor
class MeController {

    private final UserQueryService userQueryService;
    private final UserService userService;

    @Operation(summary = "Get my profile", description = "Returns the profile of the user the access token belongs to.")
    @GetMapping
    ResponseEntity<MeResponse> me(@AuthenticationPrincipal String userId) {
        var user = userQueryService.findById(UUID.fromString(userId))
                .orElseThrow(() -> new UserNotFoundException("User not found: " + userId));
        return ResponseEntity.ok(MeResponse.from(user));
    }

    @Operation(summary = "Update my profile", description = "Updates the editable fields of the signed-in user's profile.")
    @PutMapping
    ResponseEntity<MeResponse> updateProfile(
            @AuthenticationPrincipal String userId,
            @Valid @RequestBody UpdateProfileRequest request) {
        var updated = userService.updateProfile(UUID.fromString(userId), request);
        return ResponseEntity.ok(MeResponse.from(updated));
    }
}
