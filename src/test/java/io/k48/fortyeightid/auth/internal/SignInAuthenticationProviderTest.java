package io.k48.fortyeightid.auth.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.k48.fortyeightid.identity.Role;
import io.k48.fortyeightid.identity.User;
import io.k48.fortyeightid.identity.UserStatus;
import io.k48.fortyeightid.shared.exception.AccountLockedException;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.CredentialsExpiredException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;

class SignInAuthenticationProviderTest {

    private final AuthService authService = mock(AuthService.class);
    private final SignInAuthenticationProvider provider = new SignInAuthenticationProvider(authService);

    static User user(boolean requiresPasswordChange) {
        var role = new Role();
        role.setName("STUDENT");
        return User.builder()
                .id(UUID.fromString("7b4c1c0e-2a52-4b9a-9d55-3f1c2a7e9b10"))
                .matricule("K48-B1-1")
                .email("test@k48.io")
                .name("Test User")
                .passwordHash("hash")
                .status(UserStatus.ACTIVE)
                .batch("B1")
                .requiresPasswordChange(requiresPasswordChange)
                .roles(Set.of(role))
                .build();
    }

    @Test
    void signsInWithTheUserIdAsPrincipalAndKeepsNoPassword() {
        when(authService.authenticate("K48-B1-1", "Secret@123")).thenReturn(user(false));

        var result = provider.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(" K48-B1-1 ", "Secret@123"));

        assertThat(result.isAuthenticated()).isTrue();
        assertThat(result.getName()).isEqualTo("7b4c1c0e-2a52-4b9a-9d55-3f1c2a7e9b10");
        assertThat(result.getCredentials()).isNull();
        assertThat(result.getAuthorities()).extracting(GrantedAuthority::getAuthority).containsExactly("ROLE_STUDENT");
    }

    @Test
    void refusesATemporaryPasswordUntilItIsChanged() {
        when(authService.authenticate("K48-B1-1", "Temp@123")).thenReturn(user(true));

        assertThatThrownBy(() -> provider.authenticate(UsernamePasswordAuthenticationToken.unauthenticated("K48-B1-1", "Temp@123")))
                .isInstanceOf(CredentialsExpiredException.class);
    }

    @Test
    void turnsALockedAccountIntoALockedSignIn() {
        when(authService.authenticate("K48-B1-1", "x")).thenThrow(new AccountLockedException(300));

        assertThatThrownBy(() -> provider.authenticate(UsernamePasswordAuthenticationToken.unauthenticated("K48-B1-1", "x")))
                .isInstanceOf(LockedException.class);
    }

    @Test
    void refusesAnEmptyFormWithoutCheckingAnyAccount() {
        assertThatThrownBy(() -> provider.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(" ", "")))
                .isInstanceOf(BadCredentialsException.class);
        verifyNoInteractions(authService);
    }
}
