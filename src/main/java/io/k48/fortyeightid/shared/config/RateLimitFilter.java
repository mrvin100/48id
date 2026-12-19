package io.k48.fortyeightid.shared.config;

import io.github.bucket4j.Bucket;
import io.github.bucket4j.BucketConfiguration;
import io.github.bucket4j.ConsumptionProbe;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.SequenceInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;

@RequiredArgsConstructor
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RateLimitFilter.class);
    private final RateLimitBucketStore rateLimitBucketStore;
    private final BucketConfiguration loginRateLimit;
    private final BucketConfiguration forgotPasswordRateLimit;
    private final BucketConfiguration globalIpRateLimit;
    private final String apiPrefix;

    /** Login bodies are tiny; anything larger is not read for rate-limit keying. */
    private static final int MAX_LOGIN_BODY_BYTES = 8 * 1024;
    /** The 48ID sign-in page used by apps that sign in with OpenID Connect. */
    private static final String SIGN_IN_PAGE = "/login";
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        String path = request.getRequestURI();
        String clientIp = getClientIp(request);

        // Apply global IP rate limit first
        if (!applyGlobalIpLimit(clientIp, response)) {
            return;
        }

        // Apply endpoint-specific rate limits
        HttpServletRequest forwarded = request;
        if ("POST".equalsIgnoreCase(request.getMethod()) && path.equals(apiPrefix + "/auth/login")) {
            // The login body is JSON, so the matricule is not a request parameter:
            // read the body once, key the limit on it, and replay it downstream.
            CachedBodyRequest cached = CachedBodyRequest.wrap(request);
            forwarded = cached;
            String matricule = extractMatricule(cached.body());
            if (matricule != null
                    && !applyEndpointLimit("login:" + matricule, response, loginRateLimit)) {
                return;
            }
        } else if ("POST".equalsIgnoreCase(request.getMethod()) && path.equals(SIGN_IN_PAGE)) {
            // The 48ID sign-in page posts a form, so the matricule is a request parameter.
            // It shares the per-matricule limit of the JSON login, and a person who
            // reaches it is sent back to the page with a message, not a JSON body.
            String matricule = request.getParameter("matricule");
            if (matricule != null && !matricule.isBlank()
                    && !tryConsume("login:" + matricule.trim().toUpperCase(Locale.ROOT), response, loginRateLimit)) {
                response.setStatus(HttpStatus.SEE_OTHER.value());
                response.setHeader("Location", request.getContextPath() + SIGN_IN_PAGE
                        + "?error=too_many_attempts&retry=" + retryAfterSeconds(response));
                return;
            }
        } else if (path.equals(apiPrefix + "/auth/forgot-password")) {
            // Use IP-based limiting for forgot-password endpoint
            if (!applyEndpointLimit("forgot-password:" + clientIp, response, forgotPasswordRateLimit)) {
                return;
            }
        }

        filterChain.doFilter(forwarded, response);
    }

    static String extractMatricule(byte[] body) {
        if (body == null || body.length == 0) {
            return null;
        }
        try {
            JsonNode node = OBJECT_MAPPER.readTree(body);
            JsonNode matricule = node == null ? null : node.get("matricule");
            if (matricule == null || !matricule.isTextual() || matricule.asText().isBlank()) {
                return null;
            }
            return matricule.asText().trim().toUpperCase(Locale.ROOT);
        } catch (IOException e) {
            // Malformed JSON is rejected later by the controller; only the IP limit applies.
            return null;
        }
    }

    private boolean applyGlobalIpLimit(String clientIp, HttpServletResponse response) {
        return applyEndpointLimit("ip:" + clientIp, response, globalIpRateLimit);
    }

    private boolean applyEndpointLimit(String key, HttpServletResponse response, BucketConfiguration config) {
        if (tryConsume(key, response, config)) {
            return true;
        }
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setContentType("application/json");
        try {
            long retryAfter = retryAfterSeconds(response);
            response.getWriter().write("{\"error\":\"Too Many Requests\",\"message\":\"Rate limit exceeded. Try again in "
                    + waitText(retryAfter) + ".\",\"retryAfterSeconds\":" + retryAfter + "}");
        } catch (IOException e) {
            log.error("Failed to write rate limit response", e);
        }
        return false;
    }

    /** The wait that {@link #tryConsume} put in the Retry-After header. */
    private static long retryAfterSeconds(HttpServletResponse response) {
        try {
            return Math.max(1, Long.parseLong(response.getHeader("Retry-After")));
        } catch (NumberFormatException e) {
            return 60;
        }
    }

    /** "45 seconds" or "10 minutes", rounded up to the minute past one minute. */
    static String waitText(long seconds) {
        if (seconds < 60) {
            return seconds + (seconds == 1 ? " second" : " seconds");
        }
        long minutes = (seconds + 59) / 60;
        return minutes + (minutes == 1 ? " minute" : " minutes");
    }

    /** Takes one token from the bucket and sets the rate-limit headers; false when none is left. */
    private boolean tryConsume(String key, HttpServletResponse response, BucketConfiguration config) {
        ConsumptionProbe probe;
        try {
            Bucket bucket = rateLimitBucketStore.resolve(key, config);
            probe = bucket.tryConsumeAndReturnRemaining(1);
        } catch (RuntimeException e) {
            // A rate-limit store outage must not take the whole API down: let the request through.
            log.error("Rate limit store unavailable, request allowed for key: {}", key, e);
            return true;
        }

        if (probe.isConsumed()) {
            // Add rate limit headers to response
            response.setHeader("X-RateLimit-Limit", String.valueOf(config.getBandwidths()[0].getCapacity()));
            response.setHeader("X-RateLimit-Remaining", String.valueOf(probe.getRemainingTokens()));
            response.setHeader("X-RateLimit-Reset", String.valueOf(System.currentTimeMillis() + config.getBandwidths()[0].getRefillPeriodNanos() / 1_000_000));
            return true;
        } else {
            // Rate limit exceeded
            response.setHeader("X-RateLimit-Limit", String.valueOf(config.getBandwidths()[0].getCapacity()));
            response.setHeader("X-RateLimit-Remaining", "0");
            long retryAfterSeconds = Math.max(1, (probe.getNanosToWaitForRefill() + 999_999_999L) / 1_000_000_000L);
            response.setHeader("Retry-After", String.valueOf(retryAfterSeconds));
            log.warn("Rate limit exceeded for key: {}", key);
            return false;
        }
    }

    /**
     * The client address as resolved by the servlet container. Behind a reverse proxy,
     * {@code server.forward-headers-strategy=native} makes Tomcat take it from
     * X-Forwarded-For only when the request comes from a trusted internal proxy, so a
     * client cannot pick its own address by sending that header.
     */
    private String getClientIp(HttpServletRequest request) {
        return request.getRemoteAddr();
    }

    /** Request wrapper that holds a small body in memory so it can be read twice. */
    static final class CachedBodyRequest extends HttpServletRequestWrapper {

        private final byte[] head;
        private final ServletInputStream rest;
        private final boolean complete;

        private CachedBodyRequest(HttpServletRequest request, byte[] head,
                                  ServletInputStream rest, boolean complete) {
            super(request);
            this.head = head;
            this.rest = rest;
            this.complete = complete;
        }

        /**
         * Reads at most {@link #MAX_LOGIN_BODY_BYTES} bytes. A larger body is still
         * passed on whole, but is not used to key the limit.
         */
        static CachedBodyRequest wrap(HttpServletRequest request) throws IOException {
            ServletInputStream original = request.getInputStream();
            if (request.getContentLengthLong() > MAX_LOGIN_BODY_BYTES) {
                return new CachedBodyRequest(request, new byte[0], original, false);
            }
            byte[] bytes = original.readNBytes(MAX_LOGIN_BODY_BYTES + 1);
            boolean complete = bytes.length <= MAX_LOGIN_BODY_BYTES;
            return new CachedBodyRequest(request, bytes, original, complete);
        }

        /** The whole body, or {@code null} when it was too large to hold. */
        byte[] body() {
            return complete ? head : null;
        }

        @Override
        public ServletInputStream getInputStream() {
            InputStream source = complete
                    ? new ByteArrayInputStream(head)
                    : new SequenceInputStream(new ByteArrayInputStream(head), rest);
            return new ServletInputStream() {
                private boolean finished;

                @Override
                public int read() throws IOException {
                    int b = source.read();
                    finished = b < 0;
                    return b;
                }

                @Override
                public int read(byte[] b, int off, int len) throws IOException {
                    int n = source.read(b, off, len);
                    finished = n < 0;
                    return n;
                }

                @Override
                public boolean isFinished() {
                    return finished;
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setReadListener(ReadListener listener) {
                    throw new UnsupportedOperationException();
                }
            };
        }

        @Override
        public BufferedReader getReader() {
            return new BufferedReader(new InputStreamReader(getInputStream(), StandardCharsets.UTF_8));
        }
    }
}
