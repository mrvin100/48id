package io.k48.fortyeightid.auth.internal;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class ExpiredTokenCleanupJobTest {

    @Test
    void deletesUnusableResetAndInviteTokensAndExpiredGrants() {
        var resetTokens = mock(PasswordResetTokenRepository.class);
        var inviteTokens = mock(OperatorInviteTokenRepository.class);
        var jdbc = mock(JdbcTemplate.class);

        new ExpiredTokenCleanupJob(resetTokens, inviteTokens, jdbc).deleteUnusableTokens();

        verify(jdbc).update(contains("DELETE FROM oauth2_authorization"), any(java.sql.Timestamp.class));

        verify(resetTokens).deleteUsedOrExpired(any(Instant.class));
        verify(inviteTokens).deleteUsedOrExpired(any(Instant.class));
    }
}
