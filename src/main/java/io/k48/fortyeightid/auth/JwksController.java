package io.k48.fortyeightid.auth;

import io.k48.fortyeightid.auth.internal.JwtTokenService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Signing keys", description = "Public keys for verifying 48ID access tokens locally")
@RestController
@RequiredArgsConstructor
public class JwksController {

    private final JwtTokenService jwtTokenService;

    @Operation(summary = "Get the signing keys", description = "JSON Web Key Set used to verify the RS256 signature of 48ID access tokens. Cache it for up to an hour.")
    @SecurityRequirements
    @GetMapping("/.well-known/jwks.json")
    public ResponseEntity<Map<String, Object>> jwks() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(java.time.Duration.ofHours(1)).cachePublic())
                .contentType(MediaType.APPLICATION_JSON)
                .body(jwtTokenService.getJwkSet());
    }
}
