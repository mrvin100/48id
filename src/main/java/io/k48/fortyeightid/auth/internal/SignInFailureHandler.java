package io.k48.fortyeightid.auth.internal;

import io.k48.fortyeightid.shared.exception.InvalidCredentialsException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.authentication.CredentialsExpiredException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;

/**
 * Sends the person back to the sign-in page with a short reason code. The page turns
 * the code into a message; nothing from the exception itself is shown.
 */
class SignInFailureHandler implements AuthenticationFailureHandler {

    private final String signInPage;

    SignInFailureHandler(String signInPage) {
        this.signInPage = signInPage;
    }

    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
                                        AuthenticationException exception) throws IOException {
        response.sendRedirect(request.getContextPath() + signInPage + "?" + query(exception, response));
    }

    /**
     * The reason code, with how long a lock lasts or how many tries remain. The tries left
     * are the fewest of the lockout count and the per-matricule rate limit, whose remaining
     * count the rate limit filter put on the response.
     */
    static String query(AuthenticationException exception, HttpServletResponse response) {
        var query = "error=" + reason(exception);
        if (exception instanceof SignInLockedException locked && locked.getRemainingSeconds() > 0) {
            return query + "&retry=" + locked.getRemainingSeconds();
        }
        if (exception instanceof InvalidCredentialsException invalid) {
            int left = invalid.getAttemptsLeft();
            Integer rateLeft = rateLimitRemaining(response);
            if (rateLeft != null) {
                left = Math.min(left, rateLeft);
            }
            if (left > 0) {
                return query + "&left=" + left;
            }
        }
        return query;
    }

    private static Integer rateLimitRemaining(HttpServletResponse response) {
        var header = response.getHeader("X-RateLimit-Remaining");
        if (header == null || header.isEmpty() || !header.chars().allMatch(Character::isDigit) || header.length() > 6) {
            return null;
        }
        return Integer.parseInt(header);
    }

    static String reason(AuthenticationException exception) {
        if (exception instanceof LockedException) {
            return "locked";
        }
        if (exception instanceof DisabledException) {
            return "suspended";
        }
        if (exception instanceof CredentialsExpiredException) {
            return "password_change";
        }
        return "credentials";
    }
}
