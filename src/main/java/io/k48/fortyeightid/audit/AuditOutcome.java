package io.k48.fortyeightid.audit;

/**
 * Result of an audited event.
 *
 * <ul>
 *   <li>{@link #SUCCESS}: the action completed.</li>
 *   <li>{@link #FAILURE}: the action was refused for an expected reason (wrong password,
 *       missing permission, business rule).</li>
 *   <li>{@link #ERROR}: the action failed on an unexpected server error.</li>
 * </ul>
 */
public enum AuditOutcome {
    SUCCESS,
    FAILURE,
    ERROR
}
