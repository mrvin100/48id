package io.k48.fortyeightid.operator.internal;

import io.k48.fortyeightid.audit.AuditService;
import io.k48.fortyeightid.auth.SignInAppDirectory;
import io.k48.fortyeightid.shared.exception.InvalidSignInAppException;
import io.k48.fortyeightid.shared.exception.SignInAppNotFoundException;
import java.net.URI;
import java.net.URISyntaxException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sign-in apps that operator teams register themselves, so a new app never needs a
 * redeploy of 48ID. The team owner manages them; every active member can see them.
 * The authorization server reads them through {@link SignInAppDirectory}.
 */
@Service
@RequiredArgsConstructor
class OperatorSignInAppService implements SignInAppDirectory {

    static final int MAX_URIS = 5;
    static final int MAX_APPS_PER_TEAM = 5;
    static final String CLIENT_ID_PREFIX = "op_";

    private static final SecureRandom RANDOM = new SecureRandom();

    private final OperatorSignInAppRepository repository;
    private final OperatorAccountService operatorAccountService;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;
    private final JdbcTemplate jdbcTemplate;

    record Created(OperatorSignInAppView app, String clientSecret) {}

    record Rotated(String clientId, String clientSecret, Instant rotatedAt) {}

    // ── Authorization server port ─────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public Optional<SignInApp> findByClientId(String clientId) {
        if (clientId == null || !clientId.startsWith(CLIENT_ID_PREFIX)) {
            return Optional.empty();
        }
        return repository.findByClientId(clientId)
                .filter(OperatorSignInApp::isEnabled)
                .map(app -> new SignInApp(app.getClientId(), app.getClientSecretHash(), app.getName(),
                        operatorAccountService.findAccount(app.getOperatorAccountId()).getName(),
                        app.redirectUriList(), app.postLogoutRedirectUriList()));
    }

    // ── Dashboard ─────────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    List<OperatorSignInAppView> list(UUID accountId, UUID userId) {
        operatorAccountService.requireMember(accountId, userId);
        return repository.findByOperatorAccountIdOrderByCreatedAtAsc(accountId).stream()
                .map(OperatorSignInAppView::of)
                .toList();
    }

    @Transactional
    Created create(UUID accountId, UUID userId, OperatorSignInAppRequest request) {
        operatorAccountService.requireOwner(accountId, userId);
        if (repository.countByOperatorAccountId(accountId) >= MAX_APPS_PER_TEAM) {
            throw new InvalidSignInAppException("A team can register at most " + MAX_APPS_PER_TEAM + " sign-in apps");
        }
        var secret = newSecret();
        var app = OperatorSignInApp.builder()
                .operatorAccountId(accountId)
                .clientId(CLIENT_ID_PREFIX + HexFormat.of().formatHex(randomBytes(12)))
                .clientSecretHash(passwordEncoder.encode(secret))
                .name(validName(request.name()))
                .redirectUris(OperatorSignInApp.join(validUris(request.redirectUris(), true)))
                .postLogoutRedirectUris(OperatorSignInApp.join(validUris(request.postLogoutRedirectUris(), false)))
                .createdBy(userId)
                .build();
        app = repository.save(app);
        auditService.log(userId, "OPERATOR_SIGN_IN_APP_CREATED", details(accountId, app));
        return new Created(OperatorSignInAppView.of(app), secret);
    }

    @Transactional
    OperatorSignInAppView update(UUID accountId, UUID appId, UUID userId, OperatorSignInAppRequest request) {
        operatorAccountService.requireOwner(accountId, userId);
        var app = find(accountId, appId);
        var redirectUris = validUris(request.redirectUris(), true);
        var removed = !redirectUris.containsAll(app.redirectUriList());
        app.setName(validName(request.name()));
        app.setRedirectUris(OperatorSignInApp.join(redirectUris));
        app.setPostLogoutRedirectUris(OperatorSignInApp.join(validUris(request.postLogoutRedirectUris(), false)));
        app.setUpdatedAt(Instant.now());
        if (removed) {
            // Codes issued for a callback that is gone must not be redeemable.
            forgetAuthorizations(app.getClientId(), false);
        }
        auditService.log(userId, "OPERATOR_SIGN_IN_APP_UPDATED", details(accountId, app));
        return OperatorSignInAppView.of(app);
    }

    @Transactional
    Rotated rotateSecret(UUID accountId, UUID appId, UUID userId) {
        operatorAccountService.requireOwner(accountId, userId);
        var app = find(accountId, appId);
        var secret = newSecret();
        var now = Instant.now();
        app.setClientSecretHash(passwordEncoder.encode(secret));
        app.setSecretRotatedAt(now);
        app.setUpdatedAt(now);
        auditService.log(userId, "OPERATOR_SIGN_IN_APP_SECRET_ROTATED", details(accountId, app));
        return new Rotated(app.getClientId(), secret, now);
    }

    @Transactional
    OperatorSignInAppView setEnabled(UUID accountId, UUID appId, UUID userId, boolean enabled) {
        operatorAccountService.requireOwner(accountId, userId);
        var app = find(accountId, appId);
        if (app.isEnabled() != enabled) {
            app.setEnabled(enabled);
            app.setUpdatedAt(Instant.now());
            if (!enabled) {
                forgetAuthorizations(app.getClientId(), false);
            }
            auditService.log(userId, enabled ? "OPERATOR_SIGN_IN_APP_ENABLED" : "OPERATOR_SIGN_IN_APP_DISABLED",
                    details(accountId, app));
        }
        return OperatorSignInAppView.of(app);
    }

    @Transactional
    void delete(UUID accountId, UUID appId, UUID userId) {
        operatorAccountService.requireOwner(accountId, userId);
        var app = find(accountId, appId);
        forgetAuthorizations(app.getClientId(), true);
        repository.delete(app);
        auditService.log(userId, "OPERATOR_SIGN_IN_APP_DELETED", details(accountId, app));
    }

    // ── Rules ─────────────────────────────────────────────────────────────────

    static String validName(String name) {
        var trimmed = name == null ? "" : name.trim();
        if (trimmed.length() < 2 || trimmed.length() > 60) {
            throw new InvalidSignInAppException("The app name must be 2 to 60 characters");
        }
        return trimmed;
    }

    /**
     * Callback URIs must be absolute https URLs with no fragment. Plain http is accepted
     * only for localhost, so a team can test on its own machine.
     */
    static List<String> validUris(List<String> uris, boolean required) {
        var cleaned = new LinkedHashSet<String>();
        if (uris != null) {
            for (var raw : uris) {
                if (raw != null && !raw.isBlank()) {
                    cleaned.add(validUri(raw.trim()));
                }
            }
        }
        if (required && cleaned.isEmpty()) {
            throw new InvalidSignInAppException("At least one redirect URI is required");
        }
        if (cleaned.size() > MAX_URIS) {
            throw new InvalidSignInAppException("At most " + MAX_URIS + " URIs are allowed");
        }
        return List.copyOf(cleaned);
    }

    private static String validUri(String value) {
        URI uri;
        try {
            uri = new URI(value);
        } catch (URISyntaxException e) {
            throw new InvalidSignInAppException("Not a valid URI: " + value);
        }
        var scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        var host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        if (host.isEmpty() || uri.getRawUserInfo() != null) {
            throw new InvalidSignInAppException("The URI needs a host and no user info: " + value);
        }
        if (uri.getRawFragment() != null) {
            throw new InvalidSignInAppException("The URI must not contain a fragment: " + value);
        }
        boolean local = host.equals("localhost") || host.equals("127.0.0.1");
        if (!scheme.equals("https") && !(scheme.equals("http") && local)) {
            throw new InvalidSignInAppException("Use https (http is only allowed for localhost): " + value);
        }
        return value;
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private OperatorSignInApp find(UUID accountId, UUID appId) {
        return repository.findByIdAndOperatorAccountId(appId, accountId)
                .orElseThrow(() -> new SignInAppNotFoundException("Sign-in app not found: " + appId));
    }

    /** Drops pending codes and issued refresh tokens, and on delete the stored consents too. */
    private void forgetAuthorizations(String clientId, boolean consents) {
        jdbcTemplate.update("DELETE FROM oauth2_authorization WHERE registered_client_id = ?", clientId);
        if (consents) {
            jdbcTemplate.update("DELETE FROM oauth2_authorization_consent WHERE registered_client_id = ?", clientId);
        }
    }

    private static Map<String, Object> details(UUID accountId, OperatorSignInApp app) {
        return Map.of("accountId", accountId.toString(), "clientId", app.getClientId(), "appName", app.getName());
    }

    private static String newSecret() {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes(32));
    }

    private static byte[] randomBytes(int size) {
        var bytes = new byte[size];
        RANDOM.nextBytes(bytes);
        return bytes;
    }
}
