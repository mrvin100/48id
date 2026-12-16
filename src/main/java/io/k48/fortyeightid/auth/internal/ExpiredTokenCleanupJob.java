package io.k48.fortyeightid.auth.internal;

import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Deletes password reset, activation and operator invite tokens that can no
 * longer be used (already used or expired), once a day. Refresh tokens live in
 * Redis with their own expiry and need no cleanup here.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class ExpiredTokenCleanupJob {

    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final OperatorInviteTokenRepository operatorInviteTokenRepository;

    @Scheduled(cron = "${fortyeightid.cleanup.tokens-cron:0 15 3 * * *}", zone = "UTC")
    @Transactional
    public void deleteUnusableTokens() {
        var now = Instant.now();
        int resetTokens = passwordResetTokenRepository.deleteUsedOrExpired(now);
        int inviteTokens = operatorInviteTokenRepository.deleteUsedOrExpired(now);
        log.info("Token cleanup removed {} reset/activation and {} operator invite tokens",
                resetTokens, inviteTokens);
    }
}
