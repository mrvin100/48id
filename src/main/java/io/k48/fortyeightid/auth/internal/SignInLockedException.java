package io.k48.fortyeightid.auth.internal;

import org.springframework.security.authentication.LockedException;

/** A locked account on the sign-in page, with how long the lock still lasts. */
class SignInLockedException extends LockedException {

    private final long remainingSeconds;

    SignInLockedException(long remainingSeconds) {
        super("Account locked for " + remainingSeconds + " seconds.");
        this.remainingSeconds = remainingSeconds;
    }

    long getRemainingSeconds() {
        return remainingSeconds;
    }
}
