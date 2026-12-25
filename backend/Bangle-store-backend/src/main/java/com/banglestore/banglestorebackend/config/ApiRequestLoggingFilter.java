package com.banglestore.banglestorebackend.config;

import com.banglestore.banglestorebackend.security.AuthenticatedPrincipal;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;
import java.util.UUID;

/**
 * Logs every /api/** and /actuator/** request and response outcome to the server console
 * with a correlation ID (X-Request-Id) without ever logging secrets, tokens, OTPs,
 * passwords, cookies, signatures, or request/response bodies.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class ApiRequestLoggingFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(ApiRequestLoggingFilter.class);
    private static final String REQ_ID_HEADER = "X-Request-Id";
    private static final String MDC_KEY = "reqId";
    private static final Set<String> SAFE_QUERY_PARAMS = Set.of(
            "category", "sort", "page", "size", "availableOnly", "status", "tableName"
    );

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();
        return !(uri.startsWith("/api/") || uri.startsWith("/actuator/"));
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String reqId = UUID.randomUUID().toString().substring(0, 8);
        long startNs = System.nanoTime();
        MDC.put(MDC_KEY, reqId);
        response.setHeader(REQ_ID_HEADER, reqId);

        String method = request.getMethod();
        String uri = request.getRequestURI();
        String ip = request.getRemoteAddr() == null ? "unknown" : request.getRemoteAddr();
        String contentType = request.getContentType();
        String querySummary = buildSafeQuerySummary(request);

        log.info("API REQ  {} {}{} ip={} contentType={}",
                method,
                uri,
                querySummary,
                ip,
                contentType == null ? "-" : contentType);

        try {
            filterChain.doFilter(request, response);
        } catch (Throwable ex) {
            long ms = (System.nanoTime() - startNs) / 1_000_000L;
            log.error("API FAIL {} {} status=UNHANDLED durationMs={} actor={} errType={} msg={}",
                    method, uri, ms, resolveActor(request), ex.getClass().getSimpleName(), safeMessage(ex.getMessage()), ex);
            throw ex;
        } finally {
            long ms = (System.nanoTime() - startNs) / 1_000_000L;
            int status = response.getStatus();
            String actor = resolveActor(request);
            if (status >= 500) {
                log.error("API RES  {} {} status={} durationMs={} actor={}", method, uri, status, ms, actor);
            } else if (status >= 400) {
                log.warn("API RES  {} {} status={} durationMs={} actor={}", method, uri, status, ms, actor);
            } else {
                log.info("API RES  {} {} status={} durationMs={} actor={}", method, uri, status, ms, actor);
            }
            MDC.remove(MDC_KEY);
        }
    }

    private String resolveActor(HttpServletRequest request) {
        Object attr = request.getAttribute("bs.actor");
        if (attr instanceof String actor && !actor.isBlank()) {
            return actor;
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AuthenticatedPrincipal principal) {
            return principal.type() + ":" + principal.id();
        }
        return "ANON";
    }

    private String buildSafeQuerySummary(HttpServletRequest request) {
        var params = request.getParameterMap();
        if (params == null || params.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder("?");
        boolean first = true;
        for (var entry : params.entrySet()) {
            if (!first) {
                sb.append('&');
            }
            first = false;
            String key = entry.getKey();
            if (SAFE_QUERY_PARAMS.contains(key)) {
                String rawVal = (entry.getValue() != null && entry.getValue().length > 0) ? entry.getValue()[0] : "";
                String val = safeMessage(rawVal);
                sb.append(key).append('=').append(val.length() > 40 ? val.substring(0, 40) + "..." : val);
            } else {
                sb.append(key).append("=[redacted]");
            }
        }
        return sb.toString();
    }

    private String safeMessage(String message) {
        if (message == null) {
            return "-";
        }
        String cleaned = message.replaceAll("[\\r\\n]+", " ");
        return cleaned.length() > 160 ? cleaned.substring(0, 160) + "..." : cleaned;
    }
}
