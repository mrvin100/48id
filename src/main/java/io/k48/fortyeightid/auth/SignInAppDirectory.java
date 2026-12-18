package io.k48.fortyeightid.auth;

import java.util.List;
import java.util.Optional;

/**
 * Sign-in apps registered outside configuration, such as the apps of operator
 * teams. The auth module asks this directory when an app starts a sign-in or
 * comes back for tokens; the operator module provides it.
 */
public interface SignInAppDirectory {

    Optional<SignInApp> findByClientId(String clientId);

    /** An app that may sign people in. A disabled app is never returned. */
    record SignInApp(
            String clientId,
            String clientSecretHash,
            String name,
            /** The operator team that owns the app, shown on the consent screen. */
            String teamName,
            List<String> redirectUris,
            List<String> postLogoutRedirectUris) {
    }
}
