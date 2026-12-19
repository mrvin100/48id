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

    /**
     * What the page shows. {@code retryAfterSeconds} is how long a blocked sign-in has to
     * wait and {@code attemptsLeft} how many tries remain after a wrong password; both are
     * null when 48ID did not send them.
     */
    record Model(Language language, String appName, String error, boolean signedIn,
                 String csrfParameter, String csrfToken, String resetPasswordUrl, String portalUrl,
                 Long retryAfterSeconds, Integer attemptsLeft) {

        Model(Language language, String appName, String error, boolean signedIn,
              String csrfParameter, String csrfToken, String resetPasswordUrl, String portalUrl) {
            this(language, appName, error, signedIn, csrfParameter, csrfToken, resetPasswordUrl, portalUrl, null, null);
        }
    }

    static String render(Model model) {
        boolean fr = model.language() == Language.FR;
        var html = new StringBuilder(4096);
        head(html, fr, fr ? "Connexion · 48ID" : "Sign in · 48ID");
        html.append("<h1>").append(fr ? "Connexion" : "Sign in").append("</h1>");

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

        var message = errorMessage(model.error(), fr, model.retryAfterSeconds(), model.attemptsLeft());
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

    /**
     * The 48ID mark, the cowrie shell of the portal (48id-web LogoMark), drawn on a
     * 16-pixel grid with its slit in the K48 lime.
     */
    static final String LOGO_SVG = "<svg class=\"logo\" viewBox=\"0 0 16 16\" shape-rendering=\"crispEdges\" "
            + "aria-hidden=\"true\" xmlns=\"http://www.w3.org/2000/svg\">"
            + "<rect width=\"16\" height=\"16\" rx=\"3\" fill=\"#0b0d0a\"/><path fill=\"#f4f4f5\" d=\"M6 1h1v1h-1zM7 1h1v1h-1zM8 1h1v1h-1zM9 1h1v1h-1zM5 2h1v1h-1zM6 2h1v1h-1zM7 2h1v1h-1zM8 2h1v1h-1zM9 2h1v1h-1zM4 3h1v1h-1zM5 3h1v1h-1zM6 3h1v1h-1zM9 3h1v1h-1zM10 3h1v1h-1zM4 4h1v1h-1zM5 4h1v1h-1zM10 4h1v1h-1zM3 5h1v1h-1zM4 5h1v1h-1zM5 5h1v1h-1zM6 5h1v1h-1zM9 5h1v1h-1zM10 5h1v1h-1zM11 5h1v1h-1zM3 6h1v1h-1zM4 6h1v1h-1zM6 6h1v1h-1zM9 6h1v1h-1zM11 6h1v1h-1zM3 7h1v1h-1zM4 7h1v1h-1zM5 7h1v1h-1zM6 7h1v1h-1zM9 7h1v1h-1zM10 7h1v1h-1zM11 7h1v1h-1zM3 8h1v1h-1zM4 8h1v1h-1zM6 8h1v1h-1zM9 8h1v1h-1zM11 8h1v1h-1zM3 9h1v1h-1zM4 9h1v1h-1zM5 9h1v1h-1zM6 9h1v1h-1zM9 9h1v1h-1zM10 9h1v1h-1zM11 9h1v1h-1zM3 10h1v1h-1zM4 10h1v1h-1zM6 10h1v1h-1zM9 10h1v1h-1zM11 10h1v1h-1zM4 11h1v1h-1zM5 11h1v1h-1zM6 11h1v1h-1zM9 11h1v1h-1zM10 11h1v1h-1zM4 12h1v1h-1zM5 12h1v1h-1zM10 12h1v1h-1zM5 13h1v1h-1zM6 13h1v1h-1zM9 13h1v1h-1zM6 14h1v1h-1zM7 14h1v1h-1z\"/><path fill=\"#a1a1aa\" d=\"M10 2h1v1h-1zM11 3h1v1h-1zM11 4h1v1h-1zM12 5h1v1h-1zM12 6h1v1h-1zM12 7h1v1h-1zM12 8h1v1h-1zM12 9h1v1h-1zM12 10h1v1h-1zM11 11h1v1h-1zM11 12h1v1h-1zM10 13h1v1h-1zM8 14h1v1h-1zM9 14h1v1h-1z\"/><path fill=\"#c6f432\" d=\"M7 3h1v1h-1zM8 3h1v1h-1zM7 4h1v1h-1zM8 4h1v1h-1zM7 5h1v1h-1zM8 5h1v1h-1zM7 6h1v1h-1zM8 6h1v1h-1zM7 7h1v1h-1zM8 7h1v1h-1zM7 8h1v1h-1zM8 8h1v1h-1zM7 9h1v1h-1zM8 9h1v1h-1zM7 10h1v1h-1zM8 10h1v1h-1zM7 11h1v1h-1zM8 11h1v1h-1zM7 12h1v1h-1zM8 12h1v1h-1zM7 13h1v1h-1zM8 13h1v1h-1z\"/>"
            + "</svg>";

    private static final String FAVICON = "data:image/svg+xml;base64,"
            + java.util.Base64.getEncoder().encodeToString(LOGO_SVG.replace(" class=\"logo\"", "")
                    .replace(" aria-hidden=\"true\"", "").getBytes(java.nio.charset.StandardCharsets.UTF_8));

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
            .append("<meta name=\"theme-color\" content=\"#0b0d0a\">")
            .append("<link rel=\"icon\" type=\"image/svg+xml\" href=\"").append(FAVICON).append("\">")
            .append("<title>").append(escape(title)).append("</title>")
            .append("<style>").append(STYLE).append("</style></head><body><main>")
            .append("<div class=\"brand\">").append(LOGO_SVG)
            .append("<span class=\"word\">48<span class=\"accent\">ID</span></span>")
            .append("<span class=\"tag\">").append(fr ? "Compte K48" : "K48 account").append("</span></div>");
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
        return errorMessage(error, fr, null, null);
    }

    /**
     * The message for a reason code. When 48ID knows how long to wait or how many tries
     * remain, the message says so, so the person knows exactly when to try again.
     */
    static String errorMessage(String error, boolean fr, Long retryAfterSeconds, Integer attemptsLeft) {
        if (error == null) {
            return null;
        }
        return switch (error) {
            case "credentials" -> credentialsMessage(fr, attemptsLeft);
            case "too_many_attempts" -> (fr ? "Trop de tentatives de connexion pour ce matricule. "
                                            : "Too many sign-in attempts for this matricule. ")
                                        + retryMessage(fr, retryAfterSeconds);
            case "locked" -> (fr ? "Trop de mots de passe incorrects : votre compte est bloqué. "
                                 : "Too many wrong passwords: your account is locked. ")
                             + retryMessage(fr, retryAfterSeconds);
            case "suspended" -> fr ? "Votre compte est suspendu. Contactez l'administration K48."
                                   : "Your account is suspended. Contact K48 administration.";
            case "password_change" -> fr ? "Votre mot de passe est temporaire. Changez-le d'abord sur le portail 48ID, puis revenez ici."
                                         : "Your password is temporary. Change it in the 48ID portal first, then come back here.";
            default -> fr ? "La connexion n'a pas abouti. Réessayez." : "Sign-in did not work. Try again.";
        };
    }

    private static String credentialsMessage(boolean fr, Integer attemptsLeft) {
        var base = fr ? "Matricule ou mot de passe incorrect." : "Matricule or password is incorrect.";
        if (attemptsLeft == null || attemptsLeft <= 0) {
            return base;
        }
        if (fr) {
            return base + " Il vous reste " + attemptsLeft + (attemptsLeft == 1 ? " essai" : " essais")
                    + " avant un blocage de " + LOCKOUT_MINUTES + " minutes.";
        }
        return base + " You have " + attemptsLeft + (attemptsLeft == 1 ? " try" : " tries")
                + " left before a " + LOCKOUT_MINUTES + "-minute lock.";
    }

    /** "Try again in N minutes", or a general wait when 48ID did not say how long. */
    static String retryMessage(boolean fr, Long retryAfterSeconds) {
        if (retryAfterSeconds == null || retryAfterSeconds <= 0) {
            return fr ? "Attendez quelques minutes avant de réessayer." : "Wait a few minutes before trying again.";
        }
        if (retryAfterSeconds < 60) {
            return fr ? "Réessayez dans " + retryAfterSeconds + " secondes."
                      : "Try again in " + retryAfterSeconds + " seconds.";
        }
        long minutes = (retryAfterSeconds + 59) / 60;
        if (fr) {
            return "Réessayez dans " + minutes + (minutes == 1 ? " minute." : " minutes.");
        }
        return "Try again in " + minutes + (minutes == 1 ? " minute." : " minutes.");
    }

    /** How long a lock lasts after too many wrong passwords, as the page tells it. */
    private static final int LOCKOUT_MINUTES = 15;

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
            :root{color-scheme:light dark;--bg:#f4f5f0;--card:#fff;--fg:#0b0d0a;--muted:#5f6359;--border:#e3e5dc;\
            --ink:#0b0d0a;--lime:#c6f432;--primary:#0b0d0a;--on-primary:#f4f4f5;--focus:#7fa300;\
            --error:#b91c1c;--error-bg:#fef2f2;--ok:#3f6212;--ok-bg:#f2fbd8}
            @media (prefers-color-scheme:dark){:root{--bg:#070806;--card:#11130f;--fg:#f4f4f5;--muted:#a1a39b;\
            --border:#23261f;--primary:#c6f432;--on-primary:#0b0d0a;--focus:#c6f432;\
            --error:#fca5a5;--error-bg:#450a0a;--ok:#d9f99d;--ok-bg:#1a2e05}}
            *{box-sizing:border-box}
            body{margin:0;min-height:100vh;display:flex;align-items:center;justify-content:center;padding:24px 16px;\
            color:var(--fg);font:15px/1.5 ui-sans-serif,system-ui,-apple-system,"Segoe UI",Roboto,sans-serif;\
            background:radial-gradient(60rem 30rem at 50% -10%,rgba(198,244,50,.22),transparent 60%),var(--bg)}
            main{position:relative;width:100%;max-width:392px;background:var(--card);border:1px solid var(--border);\
            border-radius:16px;padding:32px 28px;box-shadow:0 1px 2px rgba(11,13,10,.04),0 12px 32px -12px rgba(11,13,10,.18);\
            overflow:hidden;animation:rise .35s ease-out both}
            main::before{content:"";position:absolute;inset:0 0 auto 0;height:4px;\
            background:linear-gradient(90deg,var(--ink),var(--lime) 55%,var(--ink));background-size:200% 100%;\
            animation:sheen 6s linear infinite}
            .brand{display:flex;align-items:center;gap:10px}
            .logo{width:36px;height:36px;border-radius:9px;flex:none;box-shadow:0 0 0 1px var(--border)}
            .word{font-weight:800;font-size:20px;letter-spacing:-.01em}
            .accent{background:var(--lime);color:var(--ink);border-radius:5px;padding:0 4px;margin-left:2px}
            .tag{margin-left:auto;font-size:12px;color:var(--muted);border:1px solid var(--border);border-radius:999px;padding:2px 10px}
            h1{font-size:22px;margin:24px 0 4px}
            .lead{margin:0 0 20px;color:var(--muted)}
            .lead strong{color:var(--fg)}
            label{display:block;font-size:13px;font-weight:500;margin:14px 0 6px}
            input{width:100%;padding:10px 12px;border:1px solid var(--border);border-radius:9px;background:transparent;color:var(--fg);font:inherit}
            input:focus{outline:2px solid var(--focus);outline-offset:1px;border-color:transparent}
            button{width:100%;margin-top:22px;padding:11px 12px;border:0;border-radius:9px;background:var(--primary);\
            color:var(--on-primary);font:inherit;font-weight:600;cursor:pointer;transition:transform .12s ease,box-shadow .12s ease}
            button:hover{box-shadow:0 0 0 3px rgba(198,244,50,.45)}
            button:active{transform:translateY(1px)}
            button:focus-visible{outline:2px solid var(--focus);outline-offset:2px}
            .notice{margin:0 0 8px;padding:10px 12px;border-radius:9px;font-size:14px}
            .notice.error{background:var(--error-bg);color:var(--error)}
            .notice.ok{background:var(--ok-bg);color:var(--ok)}
            .notice a{color:inherit;font-weight:600}
            .links{margin:16px 0 0;text-align:center;font-size:14px}
            a{color:var(--fg);text-decoration-color:var(--lime);text-decoration-thickness:2px;text-underline-offset:3px}
            .scopes{margin:0 0 12px;padding-left:20px}
            .scopes li{margin:4px 0}
            .note{margin:0 0 4px;color:var(--muted);font-size:13px}
            button.secondary{margin-top:10px;background:transparent;color:var(--fg);border:1px solid var(--border)}
            .foot{margin:24px 0 0;padding-top:16px;border-top:1px solid var(--border);color:var(--muted);font-size:12px}
            @keyframes rise{from{opacity:0;transform:translateY(6px)}to{opacity:1;transform:none}}
            @keyframes sheen{to{background-position:-200% 0}}
            @media (prefers-reduced-motion:reduce){main,main::before{animation:none}}
            """;

}
