package io.k48.fortyeightid.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import io.k48.fortyeightid.identity.internal.RoleRepository;
import io.k48.fortyeightid.identity.internal.UserRepository;
import io.k48.fortyeightid.shared.exception.InvalidRoleException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class UserRoleServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private RoleRepository roleRepository;
    @InjectMocks private UserRoleService userRoleService;

    private final UUID userId = UUID.randomUUID();
    private User user;

    @BeforeEach
    void setUp() {
        user = new User();
        for (var name : new String[] {"ADMIN", "STUDENT", "OPERATOR"}) {
            when(roleRepository.findByName(name)).thenReturn(Optional.of(role(name)));
        }
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void promotingAnOperatorKeepsTheOperatorRole() {
        user.getRoles().add(role("STUDENT"));
        user.getRoles().add(role("OPERATOR"));

        var updated = userRoleService.changeRole(userId, "ADMIN");

        assertThat(names(updated)).containsExactlyInAnyOrder("ADMIN", "OPERATOR");
    }

    @Test
    void demotingAnAdminReplacesOnlyTheAdminRole() {
        user.getRoles().add(role("ADMIN"));

        var updated = userRoleService.changeRole(userId, "STUDENT");

        assertThat(names(updated)).containsExactly("STUDENT");
    }

    @Test
    void operatorCannotBeAssignedDirectly() {
        assertThatThrownBy(() -> userRoleService.changeRole(userId, "OPERATOR"))
                .isInstanceOf(InvalidRoleException.class);
    }

    private static Role role(String name) {
        var role = new Role();
        role.setName(name);
        return role;
    }

    private static java.util.List<String> names(User u) {
        return u.getRoles().stream().map(Role::getName).toList();
    }
}
