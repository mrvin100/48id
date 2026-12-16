package io.k48.fortyeightid.auth.internal;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class ExpiredTokenCleanupJobTest {

    @Test
    void deletesUnusableResetAndInviteTokens() {
        var resetTokens = mock(PasswordResetTokenRepository.class);
        var inviteTokens = mock(OperatorInviteTokenRepository.class);

        new ExpiredTokenCleanupJob(resetTokens, inviteTokens).deleteUnusableTokens();

        verify(resetTokens).deleteUsedOrExpired(any(Instant.class));
        verify(inviteTokens).deleteUsedOrExpired(any(Instant.class));
    }
}
