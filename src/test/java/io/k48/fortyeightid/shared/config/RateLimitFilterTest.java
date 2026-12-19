package io.k48.fortyeightid.shared.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RateLimitFilterTest {

    private RateLimitConfig config;
    private RateLimitFilter filter;

    @BeforeEach
    void setUp() {
        config = new RateLimitConfig();
        filter = new RateLimitFilter(new InMemoryRateLimitBucketStore(), config.loginRateLimit(), config.forgotPasswordRateLimit(),
                config.globalIpRateLimit(), "/api/v1");
    }

    private MockHttpServletRequest login(String body, String ip) {
        var request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        request.setContentType("application/json");
        request.setContent(body.getBytes(StandardCharsets.UTF_8));
        request.setRemoteAddr(ip);
        return request;
    }

    @Test
    void loginIsLimitedPerMatriculeFromTheJsonBody() throws Exception {
        for (int i = 0; i < 5; i++) {
            var response = new MockHttpServletResponse();
            filter.doFilter(login("{\"matricule\":\"K48-B1-1\",\"password\":\"x\"}", "10.0.0." + i),
                    response, new MockFilterChain());
            assertThat(response.getStatus()).isEqualTo(200);
        }

        var blocked = new MockHttpServletResponse();
        filter.doFilter(login("{\"matricule\":\" k48-b1-1 \",\"password\":\"x\"}", "10.0.0.9"),
                blocked, new MockFilterChain());
        assertThat(blocked.getStatus()).isEqualTo(429);
        assertThat(Long.parseLong(blocked.getHeader("Retry-After"))).isPositive();

        var other = new MockHttpServletResponse();
        filter.doFilter(login("{\"matricule\":\"K48-B1-2\",\"password\":\"x\"}", "10.0.0.9"),
                other, new MockFilterChain());
        assertThat(other.getStatus()).isEqualTo(200);
    }

    @Test
    void loginBodyIsStillReadableDownstream() throws Exception {
        String body = "{\"matricule\":\"K48-B1-3\",\"password\":\"secret\"}";
        var chain = new MockFilterChain();
        filter.doFilter(login(body, "10.0.1.1"), new MockHttpServletResponse(), chain);

        byte[] seen = chain.getRequest().getInputStream().readAllBytes();
        assertThat(new String(seen, StandardCharsets.UTF_8)).isEqualTo(body);
    }

    @Test
    void oversizedLoginBodyIsPassedOnWhole() throws Exception {
        String body = "{\"matricule\":\"K48-B1-4\",\"pad\":\"" + "a".repeat(10_000) + "\"}";
        var request = login(body, "10.0.2.1");
        var chain = new MockFilterChain();
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(200);
        byte[] seen = chain.getRequest().getInputStream().readAllBytes();
        assertThat(seen).hasSize(body.getBytes(StandardCharsets.UTF_8).length);
    }

    @Test
    void forwardedForHeaderDoesNotChangeTheClientAddress() throws Exception {
        int lastStatus = 0;
        for (int i = 0; i < 101; i++) {
            var request = new MockHttpServletRequest("GET", "/api/v1/me");
            request.setRemoteAddr("203.0.113.7");
            request.addHeader("X-Forwarded-For", "198.51.100." + i);
            var response = new MockHttpServletResponse();
            filter.doFilter(request, response, new MockFilterChain());
            lastStatus = response.getStatus();
        }
        assertThat(lastStatus).isEqualTo(429);
    }

    @Test
    void storeOutageLetsTheRequestThrough() throws Exception {
        RateLimitBucketStore failing = (key, configuration) -> {
            throw new IllegalStateException("redis down");
        };
        var resilient = new RateLimitFilter(failing, config.loginRateLimit(), config.forgotPasswordRateLimit(),
                config.globalIpRateLimit(), "/api/v1");
        var response = new MockHttpServletResponse();
        var chain = new MockFilterChain();
        resilient.doFilter(login("{\"matricule\":\"K48-B1-5\"}", "10.0.4.1"), response, chain);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    void malformedJsonFallsBackToTheIpLimitOnly() {
        assertThat(RateLimitFilter.extractMatricule("not json".getBytes(StandardCharsets.UTF_8))).isNull();
        assertThat(RateLimitFilter.extractMatricule("{\"matricule\":42}".getBytes(StandardCharsets.UTF_8))).isNull();
        assertThat(RateLimitFilter.extractMatricule(new byte[0])).isNull();
    }

    @Test
    void forgotPasswordUsesTheConfiguredPrefix() throws Exception {
        var prefixed = new RateLimitFilter(new InMemoryRateLimitBucketStore(), config.loginRateLimit(), config.forgotPasswordRateLimit(),
                config.globalIpRateLimit(), "/api/v2");
        int lastStatus = 0;
        for (int i = 0; i < 4; i++) {
            var request = new MockHttpServletRequest("POST", "/api/v2/auth/forgot-password");
            request.setRemoteAddr("10.0.3.1");
            var response = new MockHttpServletResponse();
            prefixed.doFilter(request, response, new MockFilterChain());
            lastStatus = response.getStatus();
        }
        assertThat(lastStatus).isEqualTo(429);
    }

    @Test
    void signInPageFormSharesTheLoginLimitAndRedirectsWithAMessage() throws Exception {
        for (int i = 0; i < 5; i++) {
            var allowed = new MockHttpServletRequest("POST", "/login");
            allowed.setRemoteAddr("10.0.9." + i);
            allowed.setParameter("matricule", "K48-B1-7");
            var response = new MockHttpServletResponse();
            filter.doFilter(allowed, response, new MockFilterChain());
            assertThat(response.getStatus()).isEqualTo(200);
        }

        var blocked = new MockHttpServletRequest("POST", "/login");
        blocked.setRemoteAddr("10.0.9.9");
        blocked.setParameter("matricule", " k48-b1-7 ");
        var response = new MockHttpServletResponse();
        var chain = new MockFilterChain();
        filter.doFilter(blocked, response, chain);

        assertThat(response.getStatus()).isEqualTo(303);
        assertThat(response.getHeader("Location")).matches("/login\\?error=too_many_attempts&retry=\\d+");
        long retry = Long.parseLong(response.getHeader("Location").replaceAll(".*retry=", ""));
        assertThat(retry).isBetween(1L, 15L * 60);
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    void saysHowLongToWaitWhenTheJsonLoginIsLimited() throws Exception {
        MockHttpServletResponse response = null;
        for (int i = 0; i < 6; i++) {
            var request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
            request.setRemoteAddr("10.0.8." + i);
            request.setContentType("application/json");
            request.setContent("{\"matricule\":\"K48-B1-8\"}".getBytes());
            response = new MockHttpServletResponse();
            filter.doFilter(request, response, new MockFilterChain());
        }

        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(response.getContentAsString())
                .contains("\"retryAfterSeconds\":" + response.getHeader("Retry-After"))
                .containsPattern("Try again in \\d+ (minutes?|seconds?)\\.");
    }

    @Test
    void writesTheWaitInMinutesPastOneMinute() {
        assertThat(RateLimitFilter.waitText(1)).isEqualTo("1 second");
        assertThat(RateLimitFilter.waitText(45)).isEqualTo("45 seconds");
        assertThat(RateLimitFilter.waitText(61)).isEqualTo("2 minutes");
        assertThat(RateLimitFilter.waitText(542)).isEqualTo("10 minutes");
    }
}
