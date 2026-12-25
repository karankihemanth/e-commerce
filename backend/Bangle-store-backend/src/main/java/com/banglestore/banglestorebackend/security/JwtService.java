package com.banglestore.banglestorebackend.security;

import io.jsonwebtoken.*;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

@Service
public class JwtService {

    private final SecretKey signingKey;
    private final long expirationMs;

    public JwtService(
            @Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.expiration-ms:900000}") long expirationMs
    ) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("JWT_SECRET must be configured.");
        }
        byte[] keyBytes = decodeSecret(secret.trim());
        if (keyBytes.length < 32) {
            throw new IllegalStateException("JWT_SECRET must decode to at least 32 bytes (256 bits) for HS256.");
        }
        this.signingKey = Keys.hmacShaKeyFor(keyBytes);
        this.expirationMs = expirationMs;
    }

    private byte[] decodeSecret(String secret) {
        try {
            if (secret.indexOf('-') >= 0 || secret.indexOf('_') >= 0) {
                return Decoders.BASE64URL.decode(secret);
            }
            return Decoders.BASE64.decode(secret);
        } catch (RuntimeException ex) {
            throw new IllegalStateException("JWT_SECRET must be valid Base64 or Base64URL encoded bytes.");
        }
    }

    public String generateToken(String userId, String name, String type) {
        if (!"CUSTOMER".equals(type) && !"ADMIN".equals(type)) {
            throw new IllegalArgumentException("Unsupported account type for JWT.");
        }
        Instant now = Instant.now();
        Instant expiresAt = now.plusMillis(expirationMs);

        return Jwts.builder()
                .header().type("JWT").and()
                .id(UUID.randomUUID().toString())
                .subject(userId)
                .claim("name", name)
                .claim("type", type)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();
    }

    public AuthenticatedPrincipal parseAndValidate(String token) {
        if (token == null || token.isBlank() || token.chars().filter(c -> c == '.').count() != 2) {
            throw new JwtException("Malformed JWT structure");
        }

        Jws<Claims> jws = Jwts.parser()
                .verifyWith(signingKey)
                .clockSkewSeconds(30)
                .build()
                .parseSignedClaims(token);

        String alg = jws.getHeader().getAlgorithm();
        if (!"HS256".equals(alg)) {
            throw new JwtException("Disallowed JWT signing algorithm");
        }

        Claims claims = jws.getPayload();
        String subject = claims.getSubject();
        String name = claims.get("name", String.class);
        String type = claims.get("type", String.class);
        String jti = claims.getId();
        Date issuedAt = claims.getIssuedAt();
        Date expiration = claims.getExpiration();

        if (subject == null || subject.isBlank()
                || name == null || name.isBlank()
                || jti == null || jti.isBlank()
                || issuedAt == null || expiration == null) {
            throw new JwtException("Missing required JWT claims");
        }
        if (!"CUSTOMER".equals(type) && !"ADMIN".equals(type)) {
            throw new JwtException("Invalid account type claim");
        }

        Instant now = Instant.now();
        if (issuedAt.toInstant().isAfter(now.plusSeconds(30))) {
            throw new JwtException("JWT issued-at timestamp is in the future");
        }
        if (!expiration.toInstant().isAfter(now)) {
            throw new ExpiredJwtException(jws.getHeader(), claims, "JWT has expired");
        }

        return new AuthenticatedPrincipal(subject, name, type);
    }

    public long getExpirationMs() {
        return expirationMs;
    }
}
