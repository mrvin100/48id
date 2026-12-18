package io.k48.fortyeightid.auth.internal;

import java.util.List;
import java.util.Locale;
import org.springframework.web.util.HtmlUtils;

/**
 * The 48ID sign-in page, in French or English after the browser's language. It is
 * plain HTML with inline styles and no script, so it works under a strict content
 * security policy. Every value that comes from a request is escaped.
 */
final class SignInPage {

    private SignInPage() {
    }

    enum Language {
        FR, EN;

        static Language from(String acceptLanguage) {
            if (acceptLanguage == null || acceptLanguage.isBlank()) {
                return FR;
            }
            return acceptLanguage.trim().toLowerCase(Locale.ROOT).startsWith("en") ? EN : FR;
        }
    }

    record Model(Language language, String appName, String error, boolean signedIn,
                 String csrfParameter, String csrfToken, String resetPasswordUrl, String portalUrl) {
    }

    static String render(Model model) {
        boolean fr = model.language() == Language.FR;
        var html = new StringBuilder(4096);
        html.append("<!DOCTYPE html><html lang=\"").append(fr ? "fr" : "en").append("\"><head>")
            .append("<meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
            .append("<meta name=\"robots\" content=\"noindex\">")
            .append("<title>").append(fr ? "Connexion · 48ID" : "Sign in · 48ID").append("</title>")
            .append("<style>").append(STYLE).append("</style></head><body><main>")
            .append("<div class=\"brand\"><span class=\"mark\">48</span><span>48ID</span></div>")
            .append("<h1>").append(fr ? "Connexion" : "Sign in").append("</h1>");

        if (hasText(model.appName())) {
            html.append("<p class=\"lead\">")
                .append(fr ? "Utilisez votre compte K48 pour continuer vers " : "Use your K48 account to continue to ")
                .append("<strong>").append(escape(model.appName())).append("</strong>.</p>");
        } else {
            html.append("<p class=\"lead\">")
                .append(fr ? "Utilisez votre compte K48." : "Use your K48 account.")
                .append("</p>");
        }

        if (model.signedIn()) {
            html.append("<p class=\"notice ok\" role=\"status\">")
                .append(fr ? "Vous êtes connecté à 48ID." : "You are signed in to 48ID.")
                .append("</p>");
        }

        var message = errorMessage(model.error(), fr);
        if (message != null) {
            html.append("<p class=\"notice error\" role=\"alert\">").append(message);
            if ("password_change".equals(model.error()) && hasText(model.portalUrl())) {
                html.append(" <a href=\"").append(escape(model.portalUrl())).append("\">")
                    .append(fr ? "Ouvrir le portail 48ID" : "Open the 48ID portal").append("</a>");
            }
            html.append("</p>");
        }

        html.append("<form method=\"post\" action=\"").append(AuthorizationServerConfig.SIGN_IN_PAGE).append("\">")
            .append("<label for=\"matricule\">Matricule</label>")
            .append("<input id=\"matricule\" name=\"matricule\" autocomplete=\"username\" autocapitalize=\"characters\" ")
            .append("spellcheck=\"false\" required maxlength=\"50\" autofocus placeholder=\"K48-B1-12\">")
            .append("<label for=\"password\">").append(fr ? "Mot de passe" : "Password").append("</label>")
            .append("<input id=\"password\" name=\"password\" type=\"password\" autocomplete=\"current-password\" required maxlength=\"128\">");
        if (hasText(model.csrfParameter()) && hasText(model.csrfToken())) {
            html.append("<input type=\"hidden\" name=\"").append(escape(model.csrfParameter()))
                .append("\" value=\"").append(escape(model.csrfToken())).append("\">");
        }
        html.append("<button type=\"submit\">").append(fr ? "Se connecter" : "Sign in").append("</button></form>");

        if (hasText(model.resetPasswordUrl())) {
            html.append("<p class=\"links\"><a href=\"").append(escape(forgotPasswordUrl(model.resetPasswordUrl()))).append("\">")
                .append(fr ? "Mot de passe oublié ?" : "Forgot your password?").append("</a></p>");
        }

        html.append("<p class=\"foot\">")
            .append(fr ? "48ID est le compte unique des apprenants et alumni de K48. Votre mot de passe n'est jamais transmis à l'application."
                       : "48ID is the single account for K48 learners and alumni. Your password is never shared with the app.")
            .append("</p></main></body></html>");
        return html.toString();
    }

    record ConsentModel(Language language, String appName, String teamName, String clientId, String state,
                        List<String> scopes) {
    }

    /**
     * The consent screen: which operator app asks, which team runs it, what it receives.
     * Accepting sends the requested scopes to the authorization endpoint; refusing sends
     * none, which 48ID answers with access_denied to the app.
     */
    static String renderConsent(ConsentModel model) {
        boolean fr = model.language() == Language.FR;
        var html = new StringBuilder(4096);
        head(html, fr, fr ? "Autoriser l'accès · 48ID" : "Allow access · 48ID");
        html.append("<h1>").append(fr ? "Autoriser l'accès" : "Allow access").append("</h1>")
            .append("<p class=\"lead\"><strong>").append(escape(model.appName())).append("</strong>");
        if (hasText(model.teamName())) {
            html.append(fr ? ", une application de l'équipe " : ", an app by the team ")
                .append("<strong>").append(escape(model.teamName())).append("</strong>,");
        }
        html.append(fr ? " souhaite utiliser votre compte 48ID. Elle recevra :"
                       : " wants to use your 48ID account. It will receive:")
            .append("</p><ul class=\"scopes\">")
            .append("<li>").append(fr ? "Votre identifiant 48ID" : "Your 48ID identifier").append("</li>");
        if (model.scopes().contains("profile")) {
            html.append("<li>").append(fr ? "Votre nom, votre matricule, votre promotion et votre spécialité"
                                          : "Your name, matricule, batch and specialization").append("</li>");
        }
        if (model.scopes().contains("email")) {
            html.append("<li>").append(fr ? "Votre adresse email" : "Your email address").append("</li>");
        }
        html.append("</ul><p class=\"note\">")
            .append(fr ? "Elle ne reçoit jamais votre mot de passe. Cette application n'est pas gérée par K48 : n'acceptez que si vous la connaissez."
                       : "It never receives your password. This app is not run by K48: only accept if you know it.")
            .append("</p>");
        html.append("<form method=\"post\" action=\"/oauth2/authorize\">")
            .append(hidden("client_id", model.clientId()))
            .append(hidden("state", model.state()));
        for (var scope : model.scopes()) {
            html.append(hidden("scope", scope));
        }
        html.append("<button type=\"submit\">").append(fr ? "Autoriser" : "Allow").append("</button></form>")
            .append("<form method=\"post\" action=\"/oauth2/authorize\">")
            .append(hidden("client_id", model.clientId()))
            .append(hidden("state", model.state()))
            .append("<button type=\"submit\" class=\"secondary\">").append(fr ? "Refuser" : "Deny").append("</button></form>");
        foot(html, fr);
        return html.toString();
    }

    static String renderUnknownApp(Language language) {
        boolean fr = language == Language.FR;
        var html = new StringBuilder(2048);
        head(html, fr, "48ID");
        html.append("<h1>").append(fr ? "Application inconnue" : "Unknown app").append("</h1>")
            .append("<p class=\"lead\">")
            .append(fr ? "Cette application n'est pas, ou plus, autorisée à utiliser 48ID."
                       : "This app is not, or no longer, allowed to use 48ID.")
            .append("</p>");
        foot(html, fr);
        return html.toString();
    }

    private static void head(StringBuilder html, boolean fr, String title) {
        html.append("<!DOCTYPE html><html lang=\"").append(fr ? "fr" : "en").append("\"><head>")
            .append("<meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
            .append("<meta name=\"robots\" content=\"noindex\">")
            .append("<title>").append(escape(title)).append("</title>")
            .append("<style>").append(STYLE).append("</style></head><body><main>")
            .append("<div class=\"brand\"><span class=\"mark\">48</span><span>48ID</span></div>");
    }

    private static void foot(StringBuilder html, boolean fr) {
        html.append("<p class=\"foot\">")
            .append(fr ? "48ID est le compte unique des apprenants et alumni de K48."
                       : "48ID is the single account for K48 learners and alumni.")
            .append("</p></main></body></html>");
    }

    private static String hidden(String name, String value) {
        return "<input type=\"hidden\" name=\"" + escape(name) + "\" value=\"" + escape(value == null ? "" : value) + "\">";
    }

    static String errorMessage(String error, boolean fr) {
        if (error == null) {
            return null;
        }
        return switch (error) {
            case "credentials" -> fr ? "Matricule ou mot de passe incorrect." : "Matricule or password is incorrect.";
            case "too_many_attempts" -> fr ? "Trop de tentatives de connexion pour ce matricule. Attendez quelques minutes avant de réessayer."
                                           : "Too many sign-in attempts for this matricule. Wait a few minutes before trying again.";
            case "locked" -> fr ? "Trop d'essais. Votre compte est bloqué pendant quelques minutes, réessayez plus tard."
                                : "Too many attempts. Your account is locked for a few minutes, try again later.";
            case "suspended" -> fr ? "Votre compte est suspendu. Contactez l'administration K48."
                                   : "Your account is suspended. Contact K48 administration.";
            case "password_change" -> fr ? "Votre mot de passe est temporaire. Changez-le d'abord sur le portail 48ID, puis revenez ici."
                                         : "Your password is temporary. Change it in the 48ID portal first, then come back here.";
            default -> fr ? "La connexion n'a pas abouti. Réessayez." : "Sign-in did not work. Try again.";
        };
    }

    /** The reset link in emails points to the page that takes a token; the request page is its parent path. */
    private static String forgotPasswordUrl(String resetPasswordUrl) {
        return resetPasswordUrl.replaceFirst("/reset-password/?$", "/forgot-password");
    }

    private static String escape(String value) {
        return HtmlUtils.htmlEscape(value, "UTF-8");
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static final String STYLE = """
            :root{color-scheme:light dark;--bg:#fafafa;--card:#fff;--fg:#171717;--muted:#737373;--border:#e5e5e5;\
            --primary:#171717;--on-primary:#fafafa;--error:#b91c1c;--error-bg:#fef2f2;--ok:#15803d;--ok-bg:#f0fdf4}
            @media (prefers-color-scheme:dark){:root{--bg:#0a0a0a;--card:#171717;--fg:#fafafa;--muted:#a3a3a3;\
            --border:#262626;--primary:#fafafa;--on-primary:#171717;--error:#fca5a5;--error-bg:#450a0a;--ok:#86efac;--ok-bg:#052e16}}
            *{box-sizing:border-box}
            body{margin:0;min-height:100vh;display:flex;align-items:center;justify-content:center;padding:24px 16px;\
            background:var(--bg);color:var(--fg);font:15px/1.5 ui-sans-serif,system-ui,-apple-system,"Segoe UI",Roboto,sans-serif}
            main{width:100%;max-width:380px;background:var(--card);border:1px solid var(--border);border-radius:14px;padding:32px 28px}
            .brand{display:flex;align-items:center;gap:10px;font-weight:600;letter-spacing:.02em}
            .mark{display:inline-flex;align-items:center;justify-content:center;width:32px;height:32px;border-radius:8px;\
            background:var(--primary);color:var(--on-primary);font-size:13px;font-weight:700}
            h1{font-size:22px;margin:24px 0 4px}
            .lead{margin:0 0 20px;color:var(--muted)}
            .lead strong{color:var(--fg)}
            label{display:block;font-size:13px;font-weight:500;margin:14px 0 6px}
            input{width:100%;padding:10px 12px;border:1px solid var(--border);border-radius:8px;background:transparent;color:var(--fg);font:inherit}
            input:focus{outline:2px solid var(--primary);outline-offset:1px}
            button{width:100%;margin-top:22px;padding:11px 12px;border:0;border-radius:8px;background:var(--primary);\
            color:var(--on-primary);font:inherit;font-weight:600;cursor:pointer}
            .notice{margin:0 0 8px;padding:10px 12px;border-radius:8px;font-size:14px}
            .notice.error{background:var(--error-bg);color:var(--error)}
            .notice.ok{background:var(--ok-bg);color:var(--ok)}
            .notice a{color:inherit;font-weight:600}
            .links{margin:16px 0 0;text-align:center;font-size:14px}
            a{color:var(--fg)}
            .scopes{margin:0 0 12px;padding-left:20px}
            .scopes li{margin:4px 0}
            .note{margin:0 0 4px;color:var(--muted);font-size:13px}
            button.secondary{margin-top:10px;background:transparent;color:var(--fg);border:1px solid var(--border)}
            .foot{margin:24px 0 0;padding-top:16px;border-top:1px solid var(--border);color:var(--muted);font-size:12px}
            """;
}
