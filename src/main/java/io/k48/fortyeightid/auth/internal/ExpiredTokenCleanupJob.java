package io.k48.fortyeightid.auth.internal;

import java.sql.Timestamp;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Deletes password reset, activation and operator invite tokens that can no
 * longer be used (already used or expired), once a day, along with OIDC sign-in
 * grants whose codes and tokens have all expired. Refresh tokens of the JSON login
 * live in Redis with their own expiry and need no cleanup here.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class ExpiredTokenCleanupJob {

    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final OperatorInviteTokenRepository operatorInviteTokenRepository;
    private final JdbcTemplate jdbcTemplate;

    @Scheduled(cron = "${fortyeightid.cleanup.tokens-cron:0 15 3 * * *}", zone = "UTC")
    @Transactional
    public void deleteUnusableTokens() {
        var now = Instant.now();
        int resetTokens = passwordResetTokenRepository.deleteUsedOrExpired(now);
        int inviteTokens = operatorInviteTokenRepository.deleteUsedOrExpired(now);
        // GREATEST skips nulls, so a grant goes once its last code or token has expired.
        int grants = jdbcTemplate.update("""
                DELETE FROM oauth2_authorization
                WHERE GREATEST(authorization_code_expires_at, access_token_expires_at,
                               oidc_id_token_expires_at, refresh_token_expires_at) < ?
                """, Timestamp.from(now));
        log.info("Token cleanup removed {} reset/activation and {} operator invite tokens, and {} sign-in grants",
                resetTokens, inviteTokens, grants);
    }
}
