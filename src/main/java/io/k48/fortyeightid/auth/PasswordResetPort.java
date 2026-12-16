package io.k48.fortyeightid.auth;

import io.k48.fortyeightid.identity.User;

/**
 * Public port for password-reset and account-activation flows.
 * Implemented by the auth module internals.
 */
public interface PasswordResetPort {

    /**
     * Generates a password reset token, persists it, and dispatches
     * the reset email asynchronously. All existing password reset tokens
     * for the user are invalidated first.
     */
    void initiatePasswordReset(User user);

    /**
     * Sends a newly provisioned user their matricule and temporary password.
     * No activation link: the first successful login activates the account.
     */
    void sendWelcomeCredentials(User user, String temporaryPassword);
}
