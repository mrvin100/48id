package io.k48.fortyeightid.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.k48.fortyeightid.identity.internal.UserRepository;
import io.k48.fortyeightid.shared.exception.InvalidStatusTransitionException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class UserStatusTest {

    @Mock private UserRepository userRepository;
    @InjectMocks private UserStatusService userStatusService;

    @ParameterizedTest
    @CsvSource({
            "PENDING_ACTIVATION, ACTIVE",
            "PENDING_ACTIVATION, SUSPENDED",
            "ACTIVE, SUSPENDED",
            "SUSPENDED, ACTIVE"
    })
    void canTransitionTo_shouldAllowLifecycleTransitions(UserStatus from, UserStatus to) {
        assertThat(from.canTransitionTo(to)).isTrue();
    }

    @ParameterizedTest
    @CsvSource({
            "ACTIVE, PENDING_ACTIVATION",
            "SUSPENDED, PENDING_ACTIVATION",
            "PENDING_ACTIVATION, PENDING_ACTIVATION",
            "ACTIVE, ACTIVE",
            "SUSPENDED, SUSPENDED"
    })
    void canTransitionTo_shouldRejectOtherTransitions(UserStatus from, UserStatus to) {
        assertThat(from.canTransitionTo(to)).isFalse();
    }

    @Test
    void changeStatus_shouldThrowBusinessError_whenTransitionIsInvalid() {
        var user = User.builder().id(UUID.randomUUID()).status(UserStatus.SUSPENDED).build();
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> userStatusService.changeStatus(user.getId(), UserStatus.SUSPENDED))
                .isInstanceOf(InvalidStatusTransitionException.class)
                .hasMessage("Cannot change account status from SUSPENDED to SUSPENDED");
        verify(userRepository, never()).save(any());
    }

    @Test
    void changeStatus_shouldSave_whenTransitionIsAllowed() {
        var user = User.builder().id(UUID.randomUUID()).status(UserStatus.ACTIVE).build();
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);

        var updated = userStatusService.changeStatus(user.getId(), UserStatus.SUSPENDED);

        assertThat(updated.getStatus()).isEqualTo(UserStatus.SUSPENDED);
    }
}
