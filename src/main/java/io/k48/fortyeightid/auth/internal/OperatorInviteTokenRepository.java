package io.k48.fortyeightid.auth.internal;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface OperatorInviteTokenRepository extends JpaRepository<OperatorInviteToken, UUID> {

    Optional<OperatorInviteToken> findByToken(String token);

    void deleteAllByUserId(UUID userId);

    /** Removes invites that can no longer be accepted: already used or past their expiry. */
    @Modifying
    @Query("DELETE FROM OperatorInviteToken t WHERE t.used = true OR t.expiresAt < :now")
    int deleteUsedOrExpired(Instant now);
}
