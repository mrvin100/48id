package io.k48.fortyeightid.auth.internal;

import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames;
import org.springframework.security.oauth2.core.oidc.OidcScopes;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import org.springframework.security.web.savedrequest.SavedRequest;
import org.springframework.stereotype.Controller;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.util.UriUtils;

/** Serves the 48ID sign-in page that apps using OpenID Connect send people to. */
@Hidden
@Controller
@RequiredArgsConstructor
class SignInPageController {

    private final RegisteredClientRepository registeredClientRepository;
    private final OidcProperties oidcProperties;
    private final HttpSessionRequestCache requestCache = new HttpSessionRequestCache();

    @Value("${fortyeightid.mail.reset-password-url}")
    private String resetPasswordUrl;

    @GetMapping(value = AuthorizationServerConfig.SIGN_IN_PAGE, produces = MediaType.TEXT_HTML_VALUE)
    @ResponseBody
    String signInPage(HttpServletRequest request, HttpServletResponse response,
                      @RequestParam(name = "error", required = false) String error,
                      @RequestParam(name = "retry", required = false) String retry,
                      @RequestParam(name = "left", required = false) String left,
                      @RequestParam(name = "signed_in", required = false) String signedIn) {
        var csrf = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
        var authorization = savedAuthorizationRequest(request, response);
        var client = client(authorization.getFirst("client_id"));
        var redirectUri = decode(authorization.getFirst("redirect_uri"));
        // Only a callback that the app registered is let through by the page's policy.
        List<String> appCallbacks = client != null && redirectUri != null && client.getRedirectUris().contains(redirectUri)
                ? List.of(redirectUri) : List.of();
        response.setHeader("Content-Security-Policy",
                AuthorizationServerConfig.signInContentSecurityPolicy(oidcProperties, appCallbacks));
        // The app can pass the language its page was in (ui_locales); otherwise the
        // browser's language decides.
        var uiLocales = authorization.getFirst("ui_locales");
        var language = SignInPage.Language.from(uiLocales != null ? decode(uiLocales) : request.getHeader("Accept-Language"));
        var attemptsLeft = boundedNumber(left, MAX_ATTEMPTS_SHOWN);
        return SignInPage.render(new SignInPage.Model(
                language,
                client == null ? null : client.getClientName(),
                error,
                signedIn != null,
                csrf == null ? null : csrf.getParameterName(),
                csrf == null ? null : csrf.getToken(),
                resetPasswordUrl,
                oidcProperties.getPortalUrl(),
                boundedNumber(retry, MAX_RETRY_SECONDS),
                attemptsLeft == null ? null : attemptsLeft.intValue()));
    }

    /** The longest wait the page will show: a day, well above any 48ID limit. */
    private static final long MAX_RETRY_SECONDS = 86_400;
    private static final long MAX_ATTEMPTS_SHOWN = 10;

    /** A small whole number from the query string, or null when it is missing or not one. */
    static Long boundedNumber(String value, long max) {
        if (value == null || value.isEmpty() || value.length() > 6 || !value.chars().allMatch(Character::isDigit)) {
            return null;
        }
        long number = Long.parseLong(value);
        return number > max ? null : number;
    }

    /**
     * Asks the person to agree before an operator team's app receives their identity.
     * 48ID shows it only for operator apps, and only until the person has agreed once.
     */
    @GetMapping(value = AuthorizationServerConfig.CONSENT_PAGE, produces = MediaType.TEXT_HTML_VALUE)
    @ResponseBody
    String consentPage(HttpServletRequest request, HttpServletResponse response,
                       @RequestParam(name = OAuth2ParameterNames.CLIENT_ID) String clientId,
                       @RequestParam(name = OAuth2ParameterNames.SCOPE, required = false) String scope,
                       @RequestParam(name = OAuth2ParameterNames.STATE) String state) {
        var client = registeredClientRepository.findByClientId(clientId);
        if (client == null) {
            response.setStatus(HttpServletResponse.SC_NOT_FOUND);
            response.setHeader("Content-Security-Policy",
                    AuthorizationServerConfig.signInContentSecurityPolicy(oidcProperties, List.of()));
            return SignInPage.renderUnknownApp(SignInPage.Language.from(request.getHeader("Accept-Language")));
        }
        response.setHeader("Content-Security-Policy",
                AuthorizationServerConfig.signInContentSecurityPolicy(oidcProperties, client.getRedirectUris()));
        var requested = scope == null ? List.<String>of() : Arrays.stream(scope.split(" "))
                .filter(s -> !s.isBlank() && !OidcScopes.OPENID.equals(s))
                .filter(client.getScopes()::contains)
                .toList();
        String teamName = client.getClientSettings().getSetting(SignInClientRepository.TEAM_NAME);
        return SignInPage.renderConsent(new SignInPage.ConsentModel(
                SignInPage.Language.from(request.getHeader("Accept-Language")),
                client.getClientName(),
                teamName,
                client.getClientId(),
                state,
                requested));
    }

    /** Query parameters of the authorization request kept in the session, if any. */
    private MultiValueMap<String, String> savedAuthorizationRequest(HttpServletRequest request,
                                                                    HttpServletResponse response) {
        SavedRequest saved = requestCache.getRequest(request, response);
        if (saved == null) {
            return new LinkedMultiValueMap<>();
        }
        return UriComponentsBuilder.fromUriString(saved.getRedirectUrl()).build(true).getQueryParams();
    }

    private RegisteredClient client(String encodedClientId) {
        var clientId = decode(encodedClientId);
        return clientId == null ? null : registeredClientRepository.findByClientId(clientId);
    }

    private static String decode(String value) {
        return value == null ? null : UriUtils.decode(value, StandardCharsets.UTF_8);
    }
}
