package io.k48.fortyeightid.auth.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import io.k48.fortyeightid.auth.ApiKeyAuthFilter;
import io.k48.fortyeightid.identity.Role;
import io.k48.fortyeightid.identity.User;
import io.k48.fortyeightid.identity.UserQueryService;
import io.k48.fortyeightid.identity.UserStatus;
import io.k48.fortyeightid.shared.exception.JwtSignatureException;
import io.k48.fortyeightid.shared.exception.JwtTokenExpiredException;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.oauth2.jwt.Jwt;

@ExtendWith(MockitoExtension.class)
class IdentityControllerTest {

    @Mock private JwtTokenService jwtTokenService;
    @Mock private UserQueryService userQueryService;
    @InjectMocks private IdentityController identityController;

    @Test
    void verifyToken_validJwt_returnsValidResponse() {
        var userId = UUID.randomUUID();
        var jwt = createMockJwt(userId.toString());
        var user = createUser(userId, UserStatus.ACTIVE);

        when(jwtTokenService.validateTokenInternal("valid-jwt")).thenReturn(jwt);
        when(userQueryService.findById(userId)).thenReturn(Optional.of(user));

        var response = identityController.verifyToken(new VerifyTokenRequest("valid-jwt"), new MockHttpServletRequest());

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody().valid()).isTrue();
        assertThat(response.getBody().user().matricule()).isEqualTo("K48-B1-1");
    }

    @Test
    void verifyToken_expiredJwt_returnsInvalidResponse() {
        when(jwtTokenService.validateTokenInternal("expired-jwt"))
                .thenThrow(new JwtTokenExpiredException("Token expired"));

        var response = identityController.verifyToken(new VerifyTokenRequest("expired-jwt"), new MockHttpServletRequest());

        assertThat(response.getBody().valid()).isFalse();
        assertThat(response.getBody().reason()).isEqualTo("TOKEN_EXPIRED");
    }

    @Test
    void verifyToken_invalidJwt_returnsInvalidResponse() {
        when(jwtTokenService.validateTokenInternal("invalid-jwt"))
                .thenThrow(new JwtSignatureException("Invalid token"));

        var response = identityController.verifyToken(new VerifyTokenRequest("invalid-jwt"), new MockHttpServletRequest());

        assertThat(response.getBody().valid()).isFalse();
        assertThat(response.getBody().reason()).isEqualTo("TOKEN_INVALID");
    }

    @Test
    void verifyToken_suspendedUser_returnsInvalidResponse() {
        var userId = UUID.randomUUID();
        var jwt = createMockJwt(userId.toString());
        var user = createUser(userId, UserStatus.SUSPENDED);

        when(jwtTokenService.validateTokenInternal("valid-jwt")).thenReturn(jwt);
        when(userQueryService.findById(userId)).thenReturn(Optional.of(user));

        var response = identityController.verifyToken(new VerifyTokenRequest("valid-jwt"), new MockHttpServletRequest());

        assertThat(response.getBody().valid()).isFalse();
        assertThat(response.getBody().reason()).isEqualTo("ACCOUNT_SUSPENDED");
    }

    @Test
    void verifyToken_userNotFound_returnsInvalidResponse() {
        var userId = UUID.randomUUID();
        var jwt = createMockJwt(userId.toString());

        when(jwtTokenService.validateTokenInternal("valid-jwt")).thenReturn(jwt);
        when(userQueryService.findById(userId)).thenReturn(Optional.empty());

        var response = identityController.verifyToken(new VerifyTokenRequest("valid-jwt"), new MockHttpServletRequest());

        assertThat(response.getBody().valid()).isFalse();
        assertThat(response.getBody().reason()).isEqualTo("USER_NOT_FOUND");
    }

    @Test
    void getPublicIdentity_returnsPublicIdentityPayload() {
        var userId = UUID.randomUUID();
        var user = createUser(userId, UserStatus.ACTIVE);
        when(userQueryService.findById(userId)).thenReturn(Optional.of(user));

        var response = identityController.getPublicIdentity(userId, new MockHttpServletRequest());

        assertThat(response.getBody().id()).isEqualTo(userId.toString());
        assertThat(response.getBody().matricule()).isEqualTo("K48-B1-1");
        assertThat(response.getBody().profileCompleted()).isTrue();
    }

    @Test
    void matriculeExists_returnsExistsResponse() {
        var user = createUser(UUID.randomUUID(), UserStatus.PENDING_ACTIVATION);
        when(userQueryService.findByMatricule("K48-B1-1")).thenReturn(Optional.of(user));

        var response = identityController.matriculeExists("K48-B1-1", new MockHttpServletRequest());

        assertThat(response.getBody().exists()).isTrue();
        assertThat(response.getBody().status()).isEqualTo("PENDING_ACTIVATION");
    }

    @Test
    void matriculeExists_returnsNotExistsResponse() {
        when(userQueryService.findByMatricule("K48-B1-404")).thenReturn(Optional.empty());

        var response = identityController.matriculeExists("K48-B1-404", new MockHttpServletRequest());

        assertThat(response.getBody().exists()).isFalse();
        assertThat(response.getBody().status()).isNull();
    }

    private Jwt createMockJwt(String subject) {
        return Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .subject(subject)
                .claim("role", "STUDENT")
                .claim("matricule", "K48-B1-1")
                .claim("name", "Test User")
                .claim("batch", "2024")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();
    }

    private User createUser(UUID id, UserStatus status) {
        var role = new Role();
        role.setName("STUDENT");

        return User.builder()
                .id(id)
                .matricule("K48-B1-1")
                .email("test@k48.io")
                .name("Test User")
                .passwordHash("hash")
                .status(status)
                .batch("2024")
                .specialization("SE")
                .phone("+237600000000")
                .profileCompleted(true)
                .roles(Set.of(role))
                .build();
    }

    @Test
    void getPublicIdentity_marksTheUserTheCallWasAbout() {
        var userId = UUID.randomUUID();
        var user = User.builder().id(userId).matricule("K48-B1-1").name("Aline Ngono")
                .email("aline.ngono@k48.io").status(UserStatus.ACTIVE).build();
        when(userQueryService.findById(userId)).thenReturn(Optional.of(user));
        var request = new MockHttpServletRequest();

        identityController.getPublicIdentity(userId, request);

        assertThat(request.getAttribute(ApiKeyAuthFilter.SUBJECT_USER_ATTRIBUTE)).isEqualTo(userId);
    }
}
