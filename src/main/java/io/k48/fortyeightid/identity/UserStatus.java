package io.k48.fortyeightid.identity;

import java.util.Set;

/**
 * Lifecycle of a 48ID account.
 *
 * <ul>
 *   <li>{@link #PENDING_ACTIVATION}: provisioned, never logged in. The first successful
 *       login activates it.</li>
 *   <li>{@link #ACTIVE}: can log in and use the K48 applications.</li>
 *   <li>{@link #SUSPENDED}: blocked by an administrator; tokens are revoked and login is
 *       refused until an administrator reactivates it.</li>
 * </ul>
 *
 * <p>Allowed transitions: PENDING_ACTIVATION → ACTIVE | SUSPENDED, ACTIVE → SUSPENDED,
 * SUSPENDED → ACTIVE. Anything else, including a transition to the current status, is
 * rejected.
 */
public enum UserStatus {
    PENDING_ACTIVATION,
    ACTIVE,
    SUSPENDED;

    public Set<UserStatus> allowedTransitions() {
        return switch (this) {
            case PENDING_ACTIVATION -> Set.of(ACTIVE, SUSPENDED);
            case ACTIVE -> Set.of(SUSPENDED);
            case SUSPENDED -> Set.of(ACTIVE);
        };
    }

    public boolean canTransitionTo(UserStatus target) {
        return allowedTransitions().contains(target);
    }
}
