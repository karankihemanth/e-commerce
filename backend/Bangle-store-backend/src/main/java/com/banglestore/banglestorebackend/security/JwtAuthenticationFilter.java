package com.banglestore.banglestorebackend.security;

import com.banglestore.banglestorebackend.repository.AdminRepository;
import com.banglestore.banglestorebackend.repository.CustomerRepository;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);
    private final JwtService jwtService;
    private final AdminRepository adminRepository;
    private final CustomerRepository customerRepository;

    public JwtAuthenticationFilter(
            JwtService jwtService,
            AdminRepository adminRepository,
            CustomerRepository customerRepository
    ) {
        this.jwtService = jwtService;
        this.adminRepository = adminRepository;
        this.customerRepository = customerRepository;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);

        if (authHeader == null || authHeader.isBlank()) {
            filterChain.doFilter(request, response);
            return;
        }

        if (!authHeader.startsWith("Bearer ")) {
            log.warn("AUTH 401 {} {} reason=invalid_header_format", request.getMethod(), request.getRequestURI());
            writeUnauthorized(response, "Invalid Authorization header format.");
            return;
        }

        String token = authHeader.substring(7).trim();
        if (token.isEmpty()) {
            log.warn("AUTH 401 {} {} reason=empty_bearer_token", request.getMethod(), request.getRequestURI());
            writeUnauthorized(response, "Bearer token is missing.");
            return;
        }

        try {
            AuthenticatedPrincipal principal = jwtService.parseAndValidate(token);

            if (!isAccountActive(principal)) {
                SecurityContextHolder.clearContext();
                log.warn("AUTH 401 {} {} reason=inactive_account actor={}:{}",
                        request.getMethod(), request.getRequestURI(), principal.type(), principal.id());
                writeUnauthorized(response, "Account is inactive or unavailable.");
                return;
            }

            request.setAttribute("bs.actor", principal.type() + ":" + principal.id());

            if (SecurityContextHolder.getContext().getAuthentication() == null) {
                UsernamePasswordAuthenticationToken authentication =
                        new UsernamePasswordAuthenticationToken(
                                principal,
                                null,
                                List.of(new SimpleGrantedAuthority("ROLE_" + principal.type()))
                        );
                authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authentication);
            }

            filterChain.doFilter(request, response);
        } catch (JwtException | IllegalArgumentException ex) {
            SecurityContextHolder.clearContext();
            log.warn("AUTH 401 {} {} reason=invalid_or_expired_jwt errType={}",
                    request.getMethod(), request.getRequestURI(), ex.getClass().getSimpleName());
            writeUnauthorized(response, "Invalid or expired authentication token.");
        }
    }

    private boolean isAccountActive(AuthenticatedPrincipal principal) {
        if (principal.isAdmin()) {
            return adminRepository.findById(principal.id())
                    .map(admin -> "ACTIVE".equals(admin.getStatus()))
                    .orElse(false);
        }
        return customerRepository.findById(principal.id())
                .map(customer -> "ACTIVE".equals(customer.getStatus()))
                .orElse(false);
    }

    private void writeUnauthorized(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(
                "{\"success\":false,\"message\":\"" + message + "\",\"data\":null,\"errors\":[]}"
        );
    }
}
