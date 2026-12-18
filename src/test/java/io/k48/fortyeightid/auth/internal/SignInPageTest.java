package io.k48.fortyeightid.auth.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.CredentialsExpiredException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;

class SignInPageTest {

    private SignInPage.Model model(SignInPage.Language language, String appName, String error) {
        return new SignInPage.Model(language, appName, error, false, "_csrf", "token-123",
                "https://48id.k48.io/reset-password", "https://48id.k48.io/login");
    }

    @Test
    void picksEnglishOnlyWhenTheBrowserAsksForIt() {
        assertThat(SignInPage.Language.from("en-US,en;q=0.9")).isEqualTo(SignInPage.Language.EN);
        assertThat(SignInPage.Language.from("fr-FR,fr;q=0.9,en;q=0.8")).isEqualTo(SignInPage.Language.FR);
        assertThat(SignInPage.Language.from(null)).isEqualTo(SignInPage.Language.FR);
    }

    @Test
    void rendersTheFormWithTheCsrfTokenAndTheAppName() {
        var html = SignInPage.render(model(SignInPage.Language.FR, "48hub", null));

        assertThat(html)
                .contains("<form method=\"post\" action=\"/login\">")
                .contains("name=\"matricule\"")
                .contains("name=\"password\" type=\"password\"")
                .contains("name=\"_csrf\" value=\"token-123\"")
                .contains("continuer vers <strong>48hub</strong>")
                .contains("href=\"https://48id.k48.io/forgot-password\"")
                .doesNotContain("<script");
    }

    @Test
    void escapesValuesThatComeFromConfigurationOrTheRequest() {
        var html = SignInPage.render(model(SignInPage.Language.EN, "<img src=x onerror=alert(1)>", null));

        assertThat(html).doesNotContain("<img src=x").contains("&lt;img src=x onerror=alert(1)&gt;");
    }

    @Test
    void explainsEachSignInFailure() {
        assertThat(SignInPage.render(model(SignInPage.Language.FR, null, "credentials")))
                .contains("Matricule ou mot de passe incorrect.");
        assertThat(SignInPage.render(model(SignInPage.Language.FR, null, "password_change")))
                .contains("mot de passe est temporaire")
                .contains("href=\"https://48id.k48.io/login\"");
        assertThat(SignInPage.render(model(SignInPage.Language.EN, null, "unexpected<b>")))
                .contains("Sign-in did not work.")
                .doesNotContain("unexpected<b>");
    }

    @Test
    void mapsFailuresToShortReasonCodes() {
        assertThat(SignInFailureHandler.reason(new BadCredentialsException("x"))).isEqualTo("credentials");
        assertThat(SignInFailureHandler.reason(new LockedException("x"))).isEqualTo("locked");
        assertThat(SignInFailureHandler.reason(new DisabledException("x"))).isEqualTo("suspended");
        assertThat(SignInFailureHandler.reason(new CredentialsExpiredException("x"))).isEqualTo("password_change");
    }

    @Test
    void allowsTheFormToRedirectOnlyToConfiguredApps() {
        var properties = new OidcProperties();
        var hub = new OidcProperties.Client();
        hub.setClientId("48hub");
        hub.setClientSecret("secret");
        hub.setRedirectUris(List.of("https://hub.k48.io/api/auth/callback", "http://localhost:3001/api/auth/callback"));
        var unconfigured = new OidcProperties.Client();
        unconfigured.setRedirectUris(List.of("https://evil.example/callback"));
        properties.getClients().put("hub", hub);
        properties.getClients().put("other", unconfigured);

        var policy = AuthorizationServerConfig.signInContentSecurityPolicy(properties, List.of("https://app.operator.test/cb"));

        assertThat(policy)
                .contains("form-action 'self' https://hub.k48.io http://localhost:3001 https://app.operator.test;")
                .contains("frame-ancestors 'none'")
                .doesNotContain("evil.example")
                .doesNotContain("script-src");
    }

    @Test
    void consentNamesTheAppTheTeamAndWhatItReceives() {
        var html = SignInPage.renderConsent(new SignInPage.ConsentModel(SignInPage.Language.FR,
                "Club app", "Robotics <Club>", "op_abc", "st<ate", List.of("profile")));

        assertThat(html)
                .contains("Club app")
                .contains("Robotics &lt;Club&gt;")
                .contains("Votre nom, votre matricule")
                .doesNotContain("Votre adresse email")
                .contains("action=\"/oauth2/authorize\"")
                .contains("name=\"client_id\" value=\"op_abc\"")
                .contains("value=\"st&lt;ate\"")
                .contains("name=\"scope\" value=\"profile\"");
    }

    @Test
    void consentRefusalSendsNoScope() {
        var html = SignInPage.renderConsent(new SignInPage.ConsentModel(SignInPage.Language.EN,
                "Club app", null, "op_abc", "s", List.of("email")));
        var refuseForm = html.substring(html.lastIndexOf("<form"));

        assertThat(refuseForm).contains("Deny").doesNotContain("name=\"scope\"");
        assertThat(html).contains("Your email address");
    }

    @Test
    void unknownAppPageSaysSo() {
        assertThat(SignInPage.renderUnknownApp(SignInPage.Language.EN)).contains("Unknown app");
    }

    @Test
    void showsThe48IdMarkAndFaviconOnEveryPage() {
        var signIn = SignInPage.render(model(SignInPage.Language.FR, "48hub", null));
        var consent = SignInPage.renderConsent(new SignInPage.ConsentModel(SignInPage.Language.EN,
                "Club app", "Club", "op_abc", "s", List.of()));
        var unknown = SignInPage.renderUnknownApp(SignInPage.Language.FR);

        for (var html : List.of(signIn, consent, unknown)) {
            assertThat(html)
                    .contains("<svg class=\"logo\"")
                    .contains("#c6f432")
                    .contains("rel=\"icon\" type=\"image/svg+xml\" href=\"data:image/svg+xml;base64,")
                    .doesNotContain("<script");
        }
        assertThat(signIn).contains("prefers-reduced-motion");
    }
}
