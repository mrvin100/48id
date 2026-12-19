package io.k48.fortyeightid.shared.exception;

import org.springframework.security.authentication.BadCredentialsException;

/**
 * A wrong matricule or password, with how many tries remain before the account is
 * locked, so the sign-in screens can tell the person.
 */
public class InvalidCredentialsException extends BadCredentialsException {

    private final int attemptsLeft;

    public InvalidCredentialsException(int attemptsLeft) {
        super("Matricule or password is incorrect.");
        this.attemptsLeft = Math.max(0, attemptsLeft);
    }

    public int getAttemptsLeft() {
        return attemptsLeft;
    }
}
