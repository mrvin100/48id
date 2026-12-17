package io.k48.fortyeightid.auth.internal;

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
        response.sendRedirect(request.getContextPath() + signInPage + "?error=" + reason(exception));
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
