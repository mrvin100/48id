package io.k48.fortyeightid.operator.internal;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** What the dashboard shows of a sign-in app. Never carries the secret or its hash. */
record OperatorSignInAppView(
        UUID id,
        String name,
        String clientId,
        List<String> redirectUris,
        List<String> postLogoutRedirectUris,
        boolean enabled,
        Instant createdAt,
        Instant updatedAt,
        Instant secretRotatedAt) {

    static OperatorSignInAppView of(OperatorSignInApp app) {
        return new OperatorSignInAppView(app.getId(), app.getName(), app.getClientId(),
                app.redirectUriList(), app.postLogoutRedirectUriList(), app.isEnabled(),
                app.getCreatedAt(), app.getUpdatedAt(), app.getSecretRotatedAt());
    }
}
