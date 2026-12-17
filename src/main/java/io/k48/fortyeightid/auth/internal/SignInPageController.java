package io.k48.fortyeightid.auth.internal;

import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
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
                      @RequestParam(name = "signed_in", required = false) String signedIn) {
        var csrf = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
        var authorization = savedAuthorizationRequest(request, response);
        // The app can pass the language its page was in (ui_locales); otherwise the
        // browser's language decides.
        var uiLocales = authorization.getFirst("ui_locales");
        var language = SignInPage.Language.from(uiLocales != null ? uiLocales : request.getHeader("Accept-Language"));
        return SignInPage.render(new SignInPage.Model(
                language,
                appName(authorization.getFirst("client_id")),
                error,
                signedIn != null,
                csrf == null ? null : csrf.getParameterName(),
                csrf == null ? null : csrf.getToken(),
                resetPasswordUrl,
                oidcProperties.getPortalUrl()));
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

    /** The name of the app the person is signing in to. */
    private String appName(String clientId) {
        if (clientId == null) {
            return null;
        }
        var client = registeredClientRepository.findByClientId(UriUtils.decode(clientId, StandardCharsets.UTF_8));
        return client == null ? null : client.getClientName();
    }
}
