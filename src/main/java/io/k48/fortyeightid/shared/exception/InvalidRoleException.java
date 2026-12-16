package io.k48.fortyeightid.shared.exception;

/**
 * Thrown when a role change names a role that does not exist or cannot be assigned
 * directly (OPERATOR is earned through operator account ownership).
 */
public class InvalidRoleException extends RuntimeException {
    public InvalidRoleException(String message) {
        super(message);
    }
}
