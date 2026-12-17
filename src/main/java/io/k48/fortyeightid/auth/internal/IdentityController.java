package io.k48.fortyeightid.auth.internal;

import io.k48.fortyeightid.auth.ApiKeyAuthFilter;
import io.k48.fortyeightid.identity.UserQueryService;
import io.k48.fortyeightid.identity.UserStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Identity checks", description = "Server-to-server checks for applications that hold a 48ID API key (X-API-Key header)")
@SecurityRequirement(name = "api-key")
@RestController
@RequestMapping("${fortyeightid.api.prefix}")
@RequiredArgsConstructor
class IdentityController {

    private final JwtTokenService jwtTokenService;
    private final UserQueryService userQueryService;

    @Operation(summary = "Verify an access token", description = "Checks a 48ID access token and returns the user it belongs to, or the reason it is not valid (TOKEN_EXPIRED, TOKEN_INVALID, ACCOUNT_SUSPENDED, USER_NOT_FOUND).")
    @PostMapping("/auth/verify-token")
    @PreAuthorize("hasRole('API_CLIENT')")
    ResponseEntity<VerifyTokenResponse> verifyToken(@Valid @RequestBody VerifyTokenRequest request,
                                                    HttpServletRequest httpRequest) {
        try {
            Jwt jwt = jwtTokenService.validateTokenInternal(request.token());
            var userId = UUID.fromString(jwt.getSubject());
            var user = userQueryService.findById(userId).orElseThrow(() -> new IllegalArgumentException("User not found"));
            httpRequest.setAttribute(ApiKeyAuthFilter.SUBJECT_USER_ATTRIBUTE, user.getId());

            if (user.getStatus() == UserStatus.SUSPENDED) {
                return ResponseEntity.ok(VerifyTokenResponse.invalid("ACCOUNT_SUSPENDED"));
            }

            var userInfo = new VerifyTokenResponse.UserInfo(
                    user.getId().toString(),
                    user.getMatricule(),
                    user.getName(),
                    user.getEmail(),
                    jwt.getClaimAsString("role"),
                    user.getBatch() != null ? user.getBatch() : "",
                    user.getSpecialization() != null ? user.getSpecialization() : ""
            );

            return ResponseEntity.ok(VerifyTokenResponse.valid(userInfo));
        } catch (io.k48.fortyeightid.shared.exception.JwtTokenExpiredException e) {
            return ResponseEntity.ok(VerifyTokenResponse.invalid("TOKEN_EXPIRED"));
        } catch (io.k48.fortyeightid.shared.exception.JwtSignatureException e) {
            return ResponseEntity.ok(VerifyTokenResponse.invalid("TOKEN_INVALID"));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.ok(VerifyTokenResponse.invalid("USER_NOT_FOUND"));
        } catch (Exception e) {
            return ResponseEntity.ok(VerifyTokenResponse.invalid("TOKEN_INVALID"));
        }
    }

    @Operation(summary = "Get a public identity", description = "Returns the public identity of a user by id: matricule, name, batch, specialization and whether the profile is complete.")
    @GetMapping("/users/{id}/identity")
    @PreAuthorize("hasRole('API_CLIENT')")
    ResponseEntity<PublicIdentityResponse> getPublicIdentity(@PathVariable UUID id, HttpServletRequest httpRequest) {
        var user = userQueryService.findById(id)
                .orElseThrow(() -> new io.k48.fortyeightid.shared.exception.UserNotFoundException("User not found: " + id));
        httpRequest.setAttribute(ApiKeyAuthFilter.SUBJECT_USER_ATTRIBUTE, user.getId());
        return ResponseEntity.ok(new PublicIdentityResponse(
                user.getId().toString(),
                user.getMatricule(),
                user.getName(),
                user.getBatch(),
                user.getSpecialization(),
                user.isProfileCompleted()
        ));
    }

    @Operation(summary = "Check a matricule", description = "Tells whether a matricule belongs to a 48ID account, and the account status when it does.")
    @GetMapping("/users/{matricule}/exists")
    @PreAuthorize("hasRole('API_CLIENT')")
    ResponseEntity<MatriculeExistsResponse> matriculeExists(@PathVariable String matricule,
                                                            HttpServletRequest httpRequest) {
        return userQueryService.findByMatricule(matricule)
                .map(user -> {
                    httpRequest.setAttribute(ApiKeyAuthFilter.SUBJECT_USER_ATTRIBUTE, user.getId());
                    return ResponseEntity.ok(MatriculeExistsResponse.exists(user.getStatus().name()));
                })
                .orElseGet(() -> ResponseEntity.ok(MatriculeExistsResponse.notExists()));
    }
}
