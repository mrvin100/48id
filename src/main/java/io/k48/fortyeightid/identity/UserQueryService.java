package io.k48.fortyeightid.identity;

import io.k48.fortyeightid.identity.internal.UserRepository;
import io.k48.fortyeightid.shared.exception.UserNotFoundException;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserQueryService {

    private final UserRepository userRepository;

    public Optional<User> findByMatricule(String matricule) {
        return userRepository.findByMatricule(matricule);
    }

    public Optional<User> findById(UUID id) {
        return userRepository.findById(id);
    }

    /** Users with the given ids, keyed by id, in one query. Unknown ids are left out. */
    public Map<UUID, User> findAllByIds(Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        var users = new HashMap<UUID, User>();
        userRepository.findAllById(ids).forEach(user -> users.put(user.getId(), user));
        return users;
    }

    public Optional<User> findByEmail(String email) {
        return userRepository.findByEmail(email);
    }

    public User getByMatricule(String matricule) {
        return userRepository.findByMatricule(matricule)
                .orElseThrow(() -> new UserNotFoundException("User not found: " + matricule));
    }

    private static final int MAX_SEARCH_LENGTH = 100;

    public Page<User> findAll(UserStatus status, String batch, String role, Pageable pageable) {
        return findAll(status, batch, role, null, pageable);
    }

    /**
     * Lists users matching every given filter. {@code search} matches the
     * matricule, name or email, case-insensitively and anywhere in the value.
     */
    public Page<User> findAll(UserStatus status, String batch, String role, String search,
                              Pageable pageable) {
        var term = search == null || search.isBlank()
                ? null
                : likePattern(search.trim().substring(0, Math.min(search.trim().length(), MAX_SEARCH_LENGTH)));
        Specification<User> spec = (root, query, cb) -> {
            var predicates = new ArrayList<Predicate>();
            if (term != null) {
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("matricule")), term, '\\'),
                        cb.like(cb.lower(root.get("name")), term, '\\'),
                        cb.like(cb.lower(root.get("email")), term, '\\')));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (batch != null) {
                predicates.add(cb.equal(root.get("batch"), batch));
            }
            if (role != null) {
                var rolesJoin = root.join("roles");
                predicates.add(cb.equal(rolesJoin.get("name"), role));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return userRepository.findAll(spec, pageable);
    }

    /** Escapes LIKE wildcards so the term is matched literally. */
    private static String likePattern(String term) {
        var escaped = term.toLowerCase(java.util.Locale.ROOT)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        return "%" + escaped + "%";
    }

    public User save(User user) {
        return userRepository.save(user);
    }

    public long count() {
        return userRepository.count();
    }

    public long countByStatus(UserStatus status) {
        return userRepository.countByStatus(status);
    }

    public long countByRolesContaining(Role role) {
        return userRepository.countByRolesContaining(role);
    }

    public boolean existsByMatricule(String matricule) {
        return userRepository.existsByMatricule(matricule);
    }

    public boolean existsByEmail(String email) {
        return userRepository.existsByEmail(email);
    }
}
