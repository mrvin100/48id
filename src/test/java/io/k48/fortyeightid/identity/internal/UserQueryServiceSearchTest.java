package io.k48.fortyeightid.identity.internal;

import static org.assertj.core.api.Assertions.assertThat;

import io.k48.fortyeightid.TestcontainersConfiguration;
import io.k48.fortyeightid.identity.User;
import io.k48.fortyeightid.identity.UserQueryService;
import io.k48.fortyeightid.identity.UserStatus;
import io.k48.fortyeightid.shared.config.JpaAuditingConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({TestcontainersConfiguration.class, JpaAuditingConfig.class, UserQueryService.class})
class UserQueryServiceSearchTest {

    @Autowired private UserRepository userRepository;
    @Autowired private UserQueryService userQueryService;

    @BeforeEach
    void setUp() {
        userRepository.deleteAll();
        userRepository.save(user("K48-B1-1", "ada@k48.io", "Ada Lovelace", UserStatus.ACTIVE));
        userRepository.save(user("K48-B1-2", "alan@k48.io", "Alan Turing", UserStatus.ACTIVE));
        userRepository.save(user("K48-B2-1", "grace_h@k48.io", "Grace Hopper", UserStatus.SUSPENDED));
    }

    @Test
    void searchMatchesNameIgnoringCase() {
        var page = userQueryService.findAll(null, null, null, "lovelace", PageRequest.of(0, 10));
        assertThat(page.getContent()).extracting(User::getMatricule).containsExactly("K48-B1-1");
    }

    @Test
    void searchMatchesPartOfTheMatricule() {
        var page = userQueryService.findAll(null, null, null, "b1-", PageRequest.of(0, 10));
        assertThat(page.getTotalElements()).isEqualTo(2);
    }

    @Test
    void searchMatchesEmailAndCombinesWithFilters() {
        var page = userQueryService.findAll(UserStatus.ACTIVE, null, null, "k48.io", PageRequest.of(0, 10));
        assertThat(page.getTotalElements()).isEqualTo(2);
    }

    @Test
    void wildcardsInTheTermAreMatchedLiterally() {
        var page = userQueryService.findAll(null, null, null, "_", PageRequest.of(0, 10));
        assertThat(page.getContent()).extracting(User::getMatricule).containsExactly("K48-B2-1");
    }

    @Test
    void blankSearchReturnsEveryone() {
        var page = userQueryService.findAll(null, null, null, "  ", PageRequest.of(0, 10));
        assertThat(page.getTotalElements()).isEqualTo(3);
    }

    private static User user(String matricule, String email, String name, UserStatus status) {
        return User.builder()
                .matricule(matricule)
                .email(email)
                .name(name)
                .passwordHash("hash")
                .status(status)
                .build();
    }
}
