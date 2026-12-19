package io.k48.fortyeightid.auth.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.k48.fortyeightid.audit.AuditService;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

@ExtendWith(MockitoExtension.class)
class LoginAttemptServiceTest {

    private static final String MATRICULE = "K48-B1-1";

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOps;

    @Mock
    private AuditService auditService;

    @InjectMocks
    private LoginAttemptService service;

    @Test
    void failedAttemptsBelowTheLimitDoNotLock() {
        when(redisTemplate.hasKey("lockout:" + MATRICULE)).thenReturn(false);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.increment("attempts:" + MATRICULE)).thenReturn(4L);

        assertThat(service.recordFailedAttempt(MATRICULE)).isFalse();

        verify(redisTemplate).expire("attempts:" + MATRICULE, 900, TimeUnit.SECONDS);
        verify(valueOps, never()).set(eq("lockout:" + MATRICULE), anyString(), eq(900L), eq(TimeUnit.SECONDS));
    }

    @Test
    void fifthFailedAttemptLocksForFifteenMinutes() {
        when(redisTemplate.hasKey("lockout:" + MATRICULE)).thenReturn(false);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.increment("attempts:" + MATRICULE)).thenReturn(5L);

        assertThat(service.recordFailedAttempt(MATRICULE)).isTrue();

        verify(valueOps).set("lockout:" + MATRICULE, "locked", 900, TimeUnit.SECONDS);
        verify(redisTemplate).delete("attempts:" + MATRICULE);
    }

    @Test
    void attemptOnALockedAccountDoesNotCountAgain() {
        when(redisTemplate.hasKey("lockout:" + MATRICULE)).thenReturn(true);

        assertThat(service.recordFailedAttempt(MATRICULE)).isTrue();

        verify(redisTemplate, never()).opsForValue();
    }

    @Test
    void successfulLoginClearsAttemptsAndLock() {
        service.resetFailedAttempts(MATRICULE);

        verify(redisTemplate).delete("attempts:" + MATRICULE);
        verify(redisTemplate).delete("lockout:" + MATRICULE);
    }

    @Test
    void adminUnlockClearsAttemptsAndLock() {
        service.unlockAccount(MATRICULE, UUID.randomUUID());

        verify(redisTemplate).delete("attempts:" + MATRICULE);
        verify(redisTemplate).delete("lockout:" + MATRICULE);
    }

    @Test
    void remainingLockoutTimeIsZeroWhenNotLocked() {
        when(redisTemplate.getExpire("lockout:" + MATRICULE)).thenReturn(-2L);
        assertThat(service.getRemainingLockoutTime(MATRICULE)).isZero();

        when(redisTemplate.getExpire("lockout:" + MATRICULE)).thenReturn(420L);
        assertThat(service.getRemainingLockoutTime(MATRICULE)).isEqualTo(420L);
    }

    @Test
    void failedAttemptsAreReadFromRedis() {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get("attempts:" + MATRICULE)).thenReturn("3", (String) null);

        assertThat(service.getFailedAttempts(MATRICULE)).isEqualTo(3);
        assertThat(service.getFailedAttempts(MATRICULE)).isZero();
    }

    @Test
    void countsTheTriesLeftBeforeTheLock() {
        when(redisTemplate.hasKey("lockout:" + MATRICULE)).thenReturn(false);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get("attempts:" + MATRICULE)).thenReturn("2");

        assertThat(service.remainingAttempts(MATRICULE)).isEqualTo(3);
    }

    @Test
    void hasNoTriesLeftWhileLocked() {
        when(redisTemplate.hasKey("lockout:" + MATRICULE)).thenReturn(true);

        assertThat(service.remainingAttempts(MATRICULE)).isZero();
    }
}
