package io.k48.fortyeightid.operator.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * An app that an operator team registered to sign people in with 48ID (OpenID Connect).
 * Only the hash of the client secret is stored; the secret itself is shown once.
 * Redirect URIs are kept as one space-separated column, since a URI holds no spaces.
 */
@Entity
@Table(name = "operator_sign_in_apps")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
class OperatorSignInApp {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "operator_account_id", nullable = false, updatable = false)
    private UUID operatorAccountId;

    @Column(name = "client_id", nullable = false, unique = true, updatable = false, length = 100)
    private String clientId;

    @Column(name = "client_secret_hash", nullable = false)
    private String clientSecretHash;

    @Column(nullable = false, length = 60)
    private String name;

    @Column(name = "redirect_uris", nullable = false)
    private String redirectUris;

    @Column(name = "post_logout_redirect_uris", nullable = false)
    @Builder.Default
    private String postLogoutRedirectUris = "";

    @Column(nullable = false)
    @Builder.Default
    private boolean enabled = true;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    @Builder.Default
    private Instant updatedAt = Instant.now();

    @Column(name = "secret_rotated_at")
    private Instant secretRotatedAt;

    List<String> redirectUriList() {
        return split(redirectUris);
    }

    List<String> postLogoutRedirectUriList() {
        return split(postLogoutRedirectUris);
    }

    static String join(List<String> uris) {
        return uris == null ? "" : String.join(" ", uris);
    }

    private static List<String> split(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        return Arrays.stream(value.trim().split("\\s+")).toList();
    }
}
