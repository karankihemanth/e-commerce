package com.banglestore.banglestorebackend.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Process-local fixed-window rate limiter for sensitive endpoints.
 * Relies on request.getRemoteAddr() (resolved via Spring's ForwardedHeaderFilter when behind a trusted proxy)
 * rather than raw untrusted X-Forwarded-For headers.
 * Note: for multi-instance production deployments, replace with Redis or API gateway throttling.
 */
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RateLimitFilter.class);
    private static final int AUTH_LIMIT_PER_MINUTE = 25;
    private static final int OTP_LIMIT_PER_MINUTE = 10;
    private static final int PAYMENT_INIT_LIMIT_PER_MINUTE = 20;
    private static final int WEBHOOK_LIMIT_PER_MINUTE = 120;
    private static final int UPLOAD_LIMIT_PER_MINUTE = 20;
    private static final int HARD_MAX_WINDOWS = 10_000;

    private final Map<String, Counter> windows = new ConcurrentHashMap<>();

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();
        return !(uri.startsWith("/api/v1/auth/")
                || uri.equals("/api/v1/payments/initiate")
                || uri.equals("/api/v1/payments/webhook")
                || (uri.equals("/api/v1/admin/products") && "POST".equalsIgnoreCase(request.getMethod()))
                || (uri.startsWith("/api/v1/admin/products/") && uri.endsWith("/images")));
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String uri = request.getRequestURI();
        String bucket;
        int maxRequests;

        if (uri.startsWith("/api/v1/auth/")) {
            boolean isOtpRoute = uri.contains("otp") || uri.contains("forgot-password") || uri.contains("reset-password");
            bucket = isOtpRoute ? "OTP" : "AUTH";
            maxRequests = isOtpRoute ? OTP_LIMIT_PER_MINUTE : AUTH_LIMIT_PER_MINUTE;
        } else if (uri.equals("/api/v1/payments/webhook")) {
            bucket = "WEBHOOK";
            maxRequests = WEBHOOK_LIMIT_PER_MINUTE;
        } else if (uri.equals("/api/v1/payments/initiate")) {
            bucket = "PAY_INIT";
            maxRequests = PAYMENT_INIT_LIMIT_PER_MINUTE;
        } else {
            bucket = "UPLOAD";
            maxRequests = UPLOAD_LIMIT_PER_MINUTE;
        }

        long minute = Instant.now().getEpochSecond() / 60;
        String ip = request.getRemoteAddr() == null ? "unknown" : request.getRemoteAddr();
        String key = ip + ":" + bucket;

        if (windows.size() > 5_000) {
            windows.entrySet().removeIf(e -> e.getValue().minute < minute);
        }
        if (!windows.containsKey(key) && windows.size() >= HARD_MAX_WINDOWS) {
            log.warn("RATE_LIMIT 429 {} {} bucket={} reason=hard_window_cap ip={}", request.getMethod(), uri, bucket, ip);
            writeTooManyRequests(response);
            return;
        }

        Counter counter = windows.compute(key, (k, existing) -> {
            if (existing == null || existing.minute != minute) {
                return new Counter(minute);
            }
            return existing;
        });

        int hits = counter.hits.incrementAndGet();
        if (hits > maxRequests) {
            log.warn("RATE_LIMIT 429 {} {} bucket={} hits={}/{} ip={}", request.getMethod(), uri, bucket, hits, maxRequests, ip);
            writeTooManyRequests(response);
            return;
        }

        filterChain.doFilter(request, response);
    }

    private void writeTooManyRequests(HttpServletResponse response) throws IOException {
        response.setStatus(429);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(
                "{\"success\":false,\"message\":\"Too many requests. Please wait a minute and try again.\",\"data\":null,\"errors\":[]}"
        );
    }

    private static final class Counter {
        private final long minute;
        private final AtomicInteger hits = new AtomicInteger(0);

        private Counter(long minute) {
            this.minute = minute;
        }
    }
}
