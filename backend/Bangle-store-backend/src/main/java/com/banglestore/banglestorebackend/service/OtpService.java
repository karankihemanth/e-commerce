package com.banglestore.banglestorebackend.service;

import com.banglestore.banglestorebackend.exception.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Single centralized Email OTP service.
 *
 * Storage note (no unapproved DB table created):
 *   Challenges are held in process-local memory bound to (normalized email + purpose).
 *   LIMITATION: Not durable across JVM restarts or shared across multiple backend instances.
 *   For horizontal scaling / restart durability, extend banglestore.otp_verifications via
 *   an approved migration to support email + ADMIN_LOGIN + PASSWORD_RESET, or back with Redis.
 */
@Service
public class OtpService {

    public enum Purpose {
        CUSTOMER_REGISTRATION("customer registration"),
        ADMIN_LOGIN("administrator sign-in"),
        PASSWORD_RESET("password reset");

        private final String displayLabel;

        Purpose(String displayLabel) {
            this.displayLabel = displayLabel;
        }

        public String getDisplayLabel() {
            return displayLabel;
        }
    }

    public record PendingRegistration(
            String name,
            String email,
            String phone,
            String passwordHash,
            String addressLine,
            String addressLine2,
            String city,
            String state,
            String postalCode,
            String countryCode
    ) {
    }

    private static final class Challenge {
        private String otpHash;
        private Instant expiresAt;
        private Instant lastSentAt;
        private int attempts;
        private int resendCount;
        private PendingRegistration pendingRegistration;
    }

    private final SecureRandom secureRandom = new SecureRandom();
    private final Map<String, Challenge> challenges = new ConcurrentHashMap<>();
    private final Map<String, Object> keyLocks = new ConcurrentHashMap<>();
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;
    private final int otpLength;
    private final int expiryMinutes;
    private final int maxAttempts;
    private final int resendCooldownSeconds;
    private final int maxResends;

    public OtpService(
            PasswordEncoder passwordEncoder,
            EmailService emailService,
            @Value("${app.otp.length:6}") int otpLength,
            @Value("${app.otp.expiry-minutes:5}") int expiryMinutes,
            @Value("${app.otp.max-attempts:5}") int maxAttempts,
            @Value("${app.otp.resend-cooldown-seconds:60}") int resendCooldownSeconds,
            @Value("${app.otp.max-resends:3}") int maxResends
    ) {
        this.passwordEncoder = passwordEncoder;
        this.emailService = emailService;
        this.otpLength = Math.max(6, Math.min(8, otpLength));
        this.expiryMinutes = expiryMinutes;
        this.maxAttempts = maxAttempts;
        this.resendCooldownSeconds = resendCooldownSeconds;
        this.maxResends = maxResends;
    }

    public int getExpiryMinutes() {
        return expiryMinutes;
    }

    public void issueRegistrationOtp(PendingRegistration registration) {
        issueOrReplace(registration.email(), Purpose.CUSTOMER_REGISTRATION, registration);
    }

    public void issueOtp(String normalizedEmail, Purpose purpose) {
        issueOrReplace(normalizedEmail, purpose, null);
    }

    public void resendOtp(String normalizedEmail, Purpose purpose) {
        String key = challengeKey(normalizedEmail, purpose);
        synchronized (lockFor(key)) {
            Challenge challenge = challenges.get(key);
            Instant now = Instant.now();
            if (challenge == null || now.isAfter(challenge.expiresAt)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "No active verification challenge found. Please restart the request.");
            }
            long elapsed = Duration.between(challenge.lastSentAt, now).getSeconds();
            if (elapsed < resendCooldownSeconds) {
                long wait = resendCooldownSeconds - elapsed;
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Please wait " + wait + " seconds before requesting another code.");
            }
            if (challenge.resendCount >= maxResends) {
                challenges.remove(key);
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Maximum resend limit reached. Please start over.");
            }

            String rawOtp = generateOtp();
            String nextHash = passwordEncoder.encode(rawOtp);
            emailService.sendOtpEmail(normalizedEmail, purpose.getDisplayLabel(), rawOtp, expiryMinutes);

            challenge.otpHash = nextHash;
            challenge.expiresAt = now.plus(Duration.ofMinutes(expiryMinutes));
            challenge.lastSentAt = now;
            challenge.attempts = 0;
            challenge.resendCount += 1;
        }
    }

    public PendingRegistration verifyRegistrationOtp(String normalizedEmail, String rawOtp) {
        Challenge verified = verifyAndConsume(normalizedEmail, Purpose.CUSTOMER_REGISTRATION, rawOtp);
        if (verified.pendingRegistration == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Registration session expired. Please register again.");
        }
        return verified.pendingRegistration;
    }

    public void verifyOtp(String normalizedEmail, Purpose purpose, String rawOtp) {
        verifyAndConsume(normalizedEmail, purpose, rawOtp);
    }

    private void issueOrReplace(String normalizedEmail, Purpose purpose, PendingRegistration pending) {
        String key = challengeKey(normalizedEmail, purpose);
        synchronized (lockFor(key)) {
            Challenge existing = challenges.get(key);
            Instant now = Instant.now();
            if (existing != null && Duration.between(existing.lastSentAt, now).getSeconds() < resendCooldownSeconds) {
                long wait = resendCooldownSeconds - Duration.between(existing.lastSentAt, now).getSeconds();
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Please wait " + wait + " seconds before requesting another code.");
            }

            pruneExpired(now);

            String rawOtp = generateOtp();
            Challenge challenge = new Challenge();
            challenge.otpHash = passwordEncoder.encode(rawOtp);
            challenge.expiresAt = now.plus(Duration.ofMinutes(expiryMinutes));
            challenge.lastSentAt = now;
            challenge.attempts = 0;
            challenge.resendCount = 0;
            challenge.pendingRegistration = pending;

            emailService.sendOtpEmail(normalizedEmail, purpose.getDisplayLabel(), rawOtp, expiryMinutes);
            challenges.put(key, challenge);
        }
    }

    private Object lockFor(String key) {
        return keyLocks.computeIfAbsent(key, k -> new Object());
    }

    private Challenge verifyAndConsume(String normalizedEmail, Purpose purpose, String rawOtp) {
        String key = challengeKey(normalizedEmail, purpose);
        Challenge challenge = challenges.get(key);
        if (challenge == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid or expired verification code.");
        }

        synchronized (challenge) {
            if (Instant.now().isAfter(challenge.expiresAt)) {
                challenges.remove(key);
                throw new ApiException(HttpStatus.BAD_REQUEST, "Verification code has expired. Please request a new one.");
            }
            if (challenge.attempts >= maxAttempts) {
                challenges.remove(key);
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Maximum verification attempts exceeded. Please request a new code.");
            }
            if (!passwordEncoder.matches(rawOtp, challenge.otpHash)) {
                challenge.attempts += 1;
                if (challenge.attempts >= maxAttempts) {
                    challenges.remove(key);
                }
                throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid verification code.");
            }
            challenges.remove(key);
            return challenge;
        }
    }

    private String generateOtp() {
        int bound = (int) Math.pow(10, otpLength);
        return String.format("%0" + otpLength + "d", secureRandom.nextInt(bound));
    }

    private String challengeKey(String email, Purpose purpose) {
        return purpose.name() + ":" + email;
    }

    private void pruneExpired(Instant now) {
        if (challenges.size() > 5_000) {
            challenges.entrySet().removeIf(entry -> now.isAfter(entry.getValue().expiresAt));
        }
        if (keyLocks.size() > 5_000) {
            keyLocks.keySet().removeIf(k -> !challenges.containsKey(k));
        }
    }
}
