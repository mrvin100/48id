package io.k48.fortyeightid.operator.internal;

import jakarta.validation.Valid;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${fortyeightid.api.prefix}/operator/sign-in-apps")
@PreAuthorize("hasRole('OPERATOR')")
@RequiredArgsConstructor
class OperatorSignInAppController {

    private final OperatorSignInAppService service;

    @GetMapping
    List<OperatorSignInAppView> list(@RequestParam UUID accountId, @AuthenticationPrincipal String userId) {
        return service.list(accountId, UUID.fromString(userId));
    }

    @PostMapping
    ResponseEntity<CreatedResponse> create(
            @Valid @RequestBody OperatorSignInAppRequest request,
            @RequestParam UUID accountId,
            @AuthenticationPrincipal String userId) {
        var created = service.create(accountId, UUID.fromString(userId), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(new CreatedResponse(created.app(), created.clientSecret()));
    }

    @PutMapping("/{appId}")
    OperatorSignInAppView update(
            @PathVariable UUID appId,
            @Valid @RequestBody OperatorSignInAppRequest request,
            @RequestParam UUID accountId,
            @AuthenticationPrincipal String userId) {
        return service.update(accountId, appId, UUID.fromString(userId), request);
    }

    @PostMapping("/{appId}/rotate-secret")
    RotatedResponse rotateSecret(
            @PathVariable UUID appId,
            @RequestParam UUID accountId,
            @AuthenticationPrincipal String userId) {
        var rotated = service.rotateSecret(accountId, appId, UUID.fromString(userId));
        return new RotatedResponse(rotated.clientId(), rotated.clientSecret(), rotated.rotatedAt());
    }

    @PutMapping("/{appId}/enabled")
    OperatorSignInAppView setEnabled(
            @PathVariable UUID appId,
            @RequestBody EnabledRequest request,
            @RequestParam UUID accountId,
            @AuthenticationPrincipal String userId) {
        return service.setEnabled(accountId, appId, UUID.fromString(userId), request.enabled());
    }

    @DeleteMapping("/{appId}")
    ResponseEntity<Void> delete(
            @PathVariable UUID appId,
            @RequestParam UUID accountId,
            @AuthenticationPrincipal String userId) {
        service.delete(accountId, appId, UUID.fromString(userId));
        return ResponseEntity.noContent().build();
    }

    record CreatedResponse(OperatorSignInAppView app, String clientSecret) {}

    record RotatedResponse(String clientId, String clientSecret, Instant rotatedAt) {}

    record EnabledRequest(boolean enabled) {}
}
