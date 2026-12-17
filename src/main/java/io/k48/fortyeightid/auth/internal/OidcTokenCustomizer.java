package io.k48.fortyeightid.auth.internal;

import io.k48.fortyeightid.identity.UserQueryService;
import io.k48.fortyeightid.identity.UserStatus;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.oidc.OidcScopes;
import org.springframework.security.oauth2.core.oidc.endpoint.OidcParameterNames;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.token.JwtEncodingContext;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenCustomizer;

/**
 * Gives OIDC access and ID tokens the same claims as the tokens of the JSON login
 * (matricule, name, role, batch), so an app reads them the same way whichever sign-in
 * it uses. The person is looked up again each time, so a suspended account gets no
 * new tokens, not even from a refresh token issued before the suspension.
 */
@RequiredArgsConstructor
class OidcTokenCustomizer implements OAuth2TokenCustomizer<JwtEncodingContext> {

    private final UserQueryService userQueryService;

    @Override
    public void customize(JwtEncodingContext context) {
        boolean accessToken = OAuth2TokenType.ACCESS_TOKEN.equals(context.getTokenType());
        boolean idToken = OidcParameterNames.ID_TOKEN.equals(context.getTokenType().getValue());
        if (!accessToken && !idToken) {
            return;
        }

        var user = parseUserId(context.getPrincipal().getName())
                .flatMap(userQueryService::findById)
                .orElseThrow(() -> invalidGrant("Unknown account."));
        if (user.getStatus() == UserStatus.SUSPENDED) {
            throw invalidGrant("Your account has been suspended. Contact K48 administration.");
        }

        var roles = new UserPrincipal(user).getAuthorities().stream()
                .map(Object::toString)
                .collect(Collectors.joining(","));

        context.getClaims()
                .subject(user.getId().toString())
                .claim("matricule", user.getMatricule())
                .claim("name", user.getName())
                .claim("role", roles)
                .claim("batch", user.getBatch() != null ? user.getBatch() : "");
        if (idToken) {
            // The ID token goes only to the app the person signed in to, which keeps a
            // copy of its member's profile without calling 48ID with an API key.
            context.getClaims().claim("preferred_username", user.getMatricule());
            if (user.getSpecialization() != null) {
                context.getClaims().claim("specialization", user.getSpecialization());
            }
            if (context.getAuthorizedScopes().contains(OidcScopes.EMAIL) && user.getEmail() != null) {
                context.getClaims().claim("email", user.getEmail());
            }
        }
    }

    private static Optional<UUID> parseUserId(String value) {
        try {
            return Optional.of(UUID.fromString(value));
        } catch (IllegalArgumentException | NullPointerException e) {
            return Optional.empty();
        }
    }

    private static OAuth2AuthenticationException invalidGrant(String description) {
        return new OAuth2AuthenticationException(new OAuth2Error(OAuth2ErrorCodes.INVALID_GRANT, description, null));
    }
}
