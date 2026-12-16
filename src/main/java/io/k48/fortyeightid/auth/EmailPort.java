package io.k48.fortyeightid.auth;

/**
 * Public port for email operations.
 * Implemented by auth module internals.
 */
public interface EmailPort {

    /**
     * Sends the welcome email with matricule and temporary password asynchronously.
     * The account is activated by the first successful login.
     */
    void sendWelcomeEmail(String toEmail, String userName, String matricule, String temporaryPassword);

    /**
     * Sends a password reset email with reset token asynchronously.
     */
    void sendPasswordResetEmail(String toEmail, String userName, String resetToken);

    /**
     * Sends an operator invite email with invite token asynchronously.
     */
    void sendOperatorInviteEmail(String toEmail, String userName, String inviteToken);
}
