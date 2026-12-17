package io.k48.fortyeightid.auth.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.k48.fortyeightid.identity.UserQueryService;
import io.k48.fortyeightid.identity.UserStatus;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.token.JwtEncodingContext;

class OidcTokenCustomizerTest {

    private final UserQueryService users = mock(UserQueryService.class);
    private final OidcTokenCustomizer customizer = new OidcTokenCustomizer(users);

    private JwtEncodingContext context(OAuth2TokenType type, JwtClaimsSet.Builder claims) {
        return context(type, claims, Set.of("openid", "profile"));
    }

    private JwtEncodingContext context(OAuth2TokenType type, JwtClaimsSet.Builder claims, Set<String> scopes) {
        var principal = UsernamePasswordAuthenticationToken.authenticated(
                "7b4c1c0e-2a52-4b9a-9d55-3f1c2a7e9b10", null, List.of());
        return JwtEncodingContext.with(JwsHeader.with(SignatureAlgorithm.RS256), claims)
                .principal(principal)
                .tokenType(type)
                .authorizedScopes(scopes)
                .build();
    }

    @Test
    void givesAccessTokensTheSameClaimsAsTheJsonLogin() {
        var user = SignInAuthenticationProviderTest.user(false);
        when(users.findById(user.getId())).thenReturn(Optional.of(user));
        var claims = JwtClaimsSet.builder().subject("ignored");

        customizer.customize(context(OAuth2TokenType.ACCESS_TOKEN, claims));

        var built = claims.build();
        assertThat(built.getSubject()).isEqualTo(user.getId().toString());
        assertThat(built.getClaims())
                .containsEntry("matricule", "K48-B1-1")
                .containsEntry("name", "Test User")
                .containsEntry("role", "ROLE_STUDENT")
                .containsEntry("batch", "B1")
                .doesNotContainKey("preferred_username");
    }

    @Test
    void addsTheMatriculeAsUsernameToIdTokens() {
        var user = SignInAuthenticationProviderTest.user(false);
        when(users.findById(user.getId())).thenReturn(Optional.of(user));
        var claims = JwtClaimsSet.builder();

        customizer.customize(context(new OAuth2TokenType("id_token"), claims));

        assertThat(claims.build().getClaims())
                .containsEntry("preferred_username", "K48-B1-1")
                .doesNotContainKey("email");
    }

    @Test
    void addsTheEmailToIdTokensOnlyWhenTheAppAskedForIt() {
        var user = SignInAuthenticationProviderTest.user(false);
        user.setSpecialization("Web");
        when(users.findById(user.getId())).thenReturn(Optional.of(user));
        var idClaims = JwtClaimsSet.builder();
        var accessClaims = JwtClaimsSet.builder();

        customizer.customize(context(new OAuth2TokenType("id_token"), idClaims, Set.of("openid", "email")));
        customizer.customize(context(OAuth2TokenType.ACCESS_TOKEN, accessClaims, Set.of("openid", "email")));

        assertThat(idClaims.build().getClaims())
                .containsEntry("email", "test@k48.io")
                .containsEntry("specialization", "Web");
        assertThat(accessClaims.build().getClaims()).doesNotContainKeys("email", "specialization");
    }

    @Test
    void refusesNewTokensForASuspendedAccount() {
        var user = SignInAuthenticationProviderTest.user(false);
        user.setStatus(UserStatus.SUSPENDED);
        when(users.findById(user.getId())).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> customizer.customize(context(OAuth2TokenType.ACCESS_TOKEN, JwtClaimsSet.builder())))
                .isInstanceOf(OAuth2AuthenticationException.class);
    }

    @Test
    void leavesRefreshTokensAlone() {
        customizer.customize(context(OAuth2TokenType.REFRESH_TOKEN, JwtClaimsSet.builder()));
        // No lookup is needed for a token type that carries no claims.
        org.mockito.Mockito.verifyNoInteractions(users);
    }
}
