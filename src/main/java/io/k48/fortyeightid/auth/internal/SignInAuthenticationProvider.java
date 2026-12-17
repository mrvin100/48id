package io.k48.fortyeightid.auth.internal;

import io.k48.fortyeightid.identity.User;
import io.k48.fortyeightid.shared.exception.AccountLockedException;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.CredentialsExpiredException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * Signs a person in on the 48ID sign-in page with the same rules as the JSON login:
 * lockout after failed attempts, suspended accounts refused, first-login activation and
 * the audit trail. The principal is the user id as a plain string, which is what the
 * stored OIDC grant and the tokens carry as {@code sub}.
 */
@RequiredArgsConstructor
class SignInAuthenticationProvider implements AuthenticationProvider {

    private final AuthService authService;

    @Override
    public Authentication authenticate(Authentication authentication) throws AuthenticationException {
        String matricule = authentication.getName() == null ? "" : authentication.getName().trim();
        String password = authentication.getCredentials() == null ? "" : authentication.getCredentials().toString();
        if (matricule.isEmpty() || password.isEmpty()) {
            throw new BadCredentialsException("Matricule or password is incorrect.");
        }

        var user = signIn(matricule, password);

        // A temporary password has to be replaced in the 48ID portal first, as the
        // JSON login asks of the apps that use it.
        if (user.isRequiresPasswordChange()) {
            throw new CredentialsExpiredException("Temporary password must be changed first.");
        }

        var authorities = new UserPrincipal(user).getAuthorities().stream()
                .map(a -> new SimpleGrantedAuthority(a.getAuthority()))
                .collect(Collectors.toList());
        return UsernamePasswordAuthenticationToken.authenticated(user.getId().toString(), null, authorities);
    }

    private User signIn(String matricule, String password) {
        try {
            return authService.authenticate(matricule, password);
        } catch (AccountLockedException e) {
            throw new LockedException("Account locked for " + e.getRemainingSeconds() + " seconds.");
        }
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return UsernamePasswordAuthenticationToken.class.isAssignableFrom(authentication);
    }
}
