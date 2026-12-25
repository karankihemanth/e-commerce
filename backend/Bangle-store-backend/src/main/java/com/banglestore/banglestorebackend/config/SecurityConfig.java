package com.banglestore.banglestorebackend.config;

import com.banglestore.banglestorebackend.repository.AdminRepository;
import com.banglestore.banglestorebackend.repository.CustomerRepository;
import com.banglestore.banglestorebackend.security.JwtAuthenticationFilter;
import com.banglestore.banglestorebackend.security.JwtService;
import com.banglestore.banglestorebackend.security.RateLimitFilter;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.web.cors.CorsConfigurationSource;

@Configuration
public class SecurityConfig {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);
    private final boolean hstsEnabled;

    public SecurityConfig(@Value("${app.security.hsts-enabled:false}") boolean hstsEnabled) {
        this.hstsEnabled = hstsEnabled;
    }

    @Bean
    public JwtAuthenticationFilter jwtAuthenticationFilter(
            JwtService jwtService,
            AdminRepository adminRepository,
            CustomerRepository customerRepository
    ) {
        return new JwtAuthenticationFilter(jwtService, adminRepository, customerRepository);
    }

    @Bean
    public RateLimitFilter rateLimitFilter() {
        return new RateLimitFilter();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtAuthenticationFilter jwtFilter,
            RateLimitFilter rateLimitFilter,
            CorsConfigurationSource corsConfigurationSource
    ) throws Exception {

        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((req, res, authEx) -> {
                            log.warn("AUTH 401 {} {} reason=unauthenticated", req.getMethod(), req.getRequestURI());
                            res.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                            res.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            res.getWriter().write(
                                    "{\"success\":false,\"message\":\"Authentication is required.\",\"data\":null,\"errors\":[]}"
                            );
                        })
                        .accessDeniedHandler((req, res, accessEx) -> {
                            log.warn("AUTH 403 {} {} reason=forbidden actor={}",
                                    req.getMethod(), req.getRequestURI(), req.getAttribute("bs.actor"));
                            res.setStatus(HttpServletResponse.SC_FORBIDDEN);
                            res.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            res.getWriter().write(
                                    "{\"success\":false,\"message\":\"You do not have permission to access this resource.\",\"data\":null,\"errors\":[]}"
                            );
                        })
                )
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health").permitAll()
                        .requestMatchers("/api/v1/auth/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/products", "/api/v1/products/**").permitAll()
                        .requestMatchers("/api/v1/cart", "/api/v1/cart/items", "/api/v1/cart/items/**").permitAll()
                        .requestMatchers("/api/v1/cart/merge").hasRole("CUSTOMER")
                        .requestMatchers(HttpMethod.POST, "/api/v1/payments/webhook").permitAll()
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        .requestMatchers(
                                "/api/v1/customer/**",
                                "/api/v1/checkout/**",
                                "/api/v1/orders/**",
                                "/api/v1/payments/**"
                        ).hasRole("CUSTOMER")
                        .anyRequest().authenticated()
                )
                .headers(headers -> {
                    headers.frameOptions(frame -> frame.deny());
                    headers.contentTypeOptions(Customizer.withDefaults());
                    headers.referrerPolicy(ref ->
                            ref.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN)
                    );
                    headers.contentSecurityPolicy(csp ->
                            csp.policyDirectives("default-src 'none'; img-src 'self' data:; frame-ancestors 'none'; base-uri 'none'")
                    );
                    headers.permissionsPolicyHeader(perm ->
                            perm.policy("camera=(), microphone=(), geolocation=()")
                    );
                    headers.cacheControl(Customizer.withDefaults());
                    if (hstsEnabled) {
                        headers.httpStrictTransportSecurity(hsts -> hsts
                                .includeSubDomains(true)
                                .maxAgeInSeconds(31536000)
                        );
                    }
                })
                .addFilterBefore(rateLimitFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
