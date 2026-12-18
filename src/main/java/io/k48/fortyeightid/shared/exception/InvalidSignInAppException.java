package io.k48.fortyeightid.shared.exception;

/** A sign-in app request that breaks a rule: name length, redirect URI shape, or a team limit. */
public class InvalidSignInAppException extends RuntimeException {
    public InvalidSignInAppException(String message) {
        super(message);
    }
}
