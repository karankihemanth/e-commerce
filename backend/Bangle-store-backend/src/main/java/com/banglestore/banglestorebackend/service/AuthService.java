package com.banglestore.banglestorebackend.service;

import com.banglestore.banglestorebackend.dto.request.*;
import com.banglestore.banglestorebackend.dto.response.AdminOtpChallengeResponse;
import com.banglestore.banglestorebackend.dto.response.AuthTokenResponse;
import com.banglestore.banglestorebackend.dto.response.CustomerResponse;
import com.banglestore.banglestorebackend.entity.Admin;
import com.banglestore.banglestorebackend.entity.Customer;
import com.banglestore.banglestorebackend.exception.ApiException;
import com.banglestore.banglestorebackend.repository.AdminRepository;
import com.banglestore.banglestorebackend.repository.CustomerRepository;
import com.banglestore.banglestorebackend.security.JwtService;
import com.banglestore.banglestorebackend.util.ActorContextHelper;
import com.banglestore.banglestorebackend.util.IdGenerator;
import com.banglestore.banglestorebackend.util.InputSanitizer;
import com.banglestore.banglestorebackend.util.InputValidator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class AuthService {

    private static final String GENERIC_OTP_SENT_MSG =
            "If the account is eligible, a verification code has been sent to the email address.";

    private final AdminRepository adminRepository;
    private final CustomerRepository customerRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final OtpService otpService;
    private final ActorContextHelper actorContextHelper;
    private final int loginMaxAttempts;
    private final int loginLockMinutes;

    // Process-local brute-force tracker keyed by (type + ":" + normalizedEmail).
    private final Map<String, LoginAttemptState> loginAttempts = new ConcurrentHashMap<>();

    public AuthService(
            AdminRepository adminRepository,
            CustomerRepository customerRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            OtpService otpService,
            ActorContextHelper actorContextHelper,
            @Value("${app.security.login-max-attempts:5}") int loginMaxAttempts,
            @Value("${app.security.login-lock-minutes:15}") int loginLockMinutes
    ) {
        this.adminRepository = adminRepository;
        this.customerRepository = customerRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.otpService = otpService;
        this.actorContextHelper = actorContextHelper;
        this.loginMaxAttempts = loginMaxAttempts;
        this.loginLockMinutes = loginLockMinutes;
    }

    public String requestCustomerRegistrationOtp(RegisterRequest request) {
        String name = InputSanitizer.sanitizeSingleLine(request.name());
        String email = InputSanitizer.normalizeEmail(request.email());
        String phone = InputSanitizer.normalizePhone(request.phone());
        String addressLine = InputSanitizer.sanitizeSingleLine(request.addressLine());
        String addressLine2 = InputSanitizer.sanitizeSingleLine(request.addressLine2());
        String city = InputSanitizer.sanitizeSingleLine(request.city());
        String state = InputSanitizer.sanitizeSingleLine(request.state());
        String postalCode = InputSanitizer.sanitizeSingleLine(request.postalCode());
        String countryCode = InputSanitizer.normalizeCountryCode(request.countryCode());

        if (!InputValidator.isValidEmail(email) || !InputValidator.isValidPhone(phone)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Please provide a valid email address and mobile number.");
        }
        if (!InputValidator.COUNTRY_CODE.matcher(countryCode).matches()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Country code must be a valid 2-letter ISO code.");
        }

        // Prevent account enumeration: respond uniformly if email or phone already exists.
        if (customerRepository.existsByEmailIgnoreCase(email) || customerRepository.existsByPhone(phone)) {
            return GENERIC_OTP_SENT_MSG;
        }

        OtpService.PendingRegistration pending = new OtpService.PendingRegistration(
                name,
                email,
                phone,
                passwordEncoder.encode(request.password()),
                addressLine,
                (addressLine2 != null && !addressLine2.isBlank()) ? addressLine2 : null,
                city,
                state,
                postalCode,
                countryCode
        );
        otpService.issueRegistrationOtp(pending);
        return GENERIC_OTP_SENT_MSG;
    }

    @Transactional
    public CustomerResponse verifyCustomerRegistrationOtp(VerifyOtpRequest request) {
        String email = InputSanitizer.normalizeEmail(request.email());
        String otp = InputSanitizer.sanitizeSingleLine(request.otp());

        OtpService.PendingRegistration pending = otpService.verifyRegistrationOtp(email, otp);

        if (customerRepository.existsByEmailIgnoreCase(pending.email())
                || customerRepository.existsByPhone(pending.phone())) {
            throw new ApiException(HttpStatus.CONFLICT, "An account with this email or mobile number already exists.");
        }

        actorContextHelper.setActor("SYSTEM", null);

        Customer customer = new Customer();
        customer.setId(IdGenerator.nextId("CUS"));
        customer.setName(pending.name());
        customer.setEmail(pending.email());
        customer.setPhone(pending.phone());
        customer.setPasswordHash(pending.passwordHash());
        customer.setPhoneVerified(false);
        customer.setAddressLine(pending.addressLine());
        customer.setAddressLine2(pending.addressLine2());
        customer.setCity(pending.city());
        customer.setState(pending.state());
        customer.setPostalCode(pending.postalCode());
        customer.setCountryCode(pending.countryCode());
        customer.setStatus("ACTIVE");
        customer = customerRepository.save(customer);

        return CustomerService.toResponse(customer);
    }

    public AuthTokenResponse loginCustomer(LoginRequest request) {
        String email = InputSanitizer.normalizeEmail(request.email());
        String attemptKey = "CUSTOMER:" + email;
        ensureNotTemporarilyLocked(attemptKey);

        Customer customer = customerRepository.findByEmailIgnoreCase(email).orElse(null);
        if (customer == null || !"ACTIVE".equals(customer.getStatus())
                || !passwordEncoder.matches(request.password(), customer.getPasswordHash())) {
            recordFailedAttempt(attemptKey);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password.");
        }

        loginAttempts.remove(attemptKey);
        String token = jwtService.generateToken(customer.getId(), customer.getName(), "CUSTOMER");
        return new AuthTokenResponse(
                token,
                jwtService.getExpirationMs() / 1000,
                customer.getId(),
                customer.getName(),
                "CUSTOMER"
        );
    }

    public String resendOtp(ResendOtpRequest request) {
        String email = InputSanitizer.normalizeEmail(request.email());
        otpService.resendOtp(email, request.purpose());
        return GENERIC_OTP_SENT_MSG;
    }

    public String forgotPassword(ForgotPasswordRequest request) {
        String email = InputSanitizer.normalizeEmail(request.email());
        Customer customer = customerRepository.findByEmailIgnoreCase(email).orElse(null);
        if (customer != null && "ACTIVE".equals(customer.getStatus())) {
            otpService.issueOtp(email, OtpService.Purpose.PASSWORD_RESET);
        }
        return GENERIC_OTP_SENT_MSG;
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        String email = InputSanitizer.normalizeEmail(request.email());
        String otp = InputSanitizer.sanitizeSingleLine(request.otp());

        otpService.verifyOtp(email, OtpService.Purpose.PASSWORD_RESET, otp);

        Customer customer = customerRepository.findByEmailIgnoreCase(email)
                .filter(c -> "ACTIVE".equals(c.getStatus()))
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Unable to reset password for this account."));

        actorContextHelper.setActor("CUSTOMER", customer.getId());
        customer.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        customerRepository.save(customer);
        loginAttempts.remove("CUSTOMER:" + email);
    }

    public AdminOtpChallengeResponse initiateAdminLogin(LoginRequest request) {
        String email = InputSanitizer.normalizeEmail(request.email());
        String attemptKey = "ADMIN:" + email;
        ensureNotTemporarilyLocked(attemptKey);

        Admin admin = adminRepository.findByEmailIgnoreCase(email).orElse(null);
        if (admin == null || !"ACTIVE".equals(admin.getStatus())
                || !passwordEncoder.matches(request.password(), admin.getPasswordHash())) {
            recordFailedAttempt(attemptKey);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid administrator credentials.");
        }

        loginAttempts.remove(attemptKey);
        otpService.issueOtp(admin.getEmail().toLowerCase(), OtpService.Purpose.ADMIN_LOGIN);
        return new AdminOtpChallengeResponse(true, maskEmail(admin.getEmail()), otpService.getExpiryMinutes());
    }

    public AuthTokenResponse verifyAdminLoginOtp(VerifyOtpRequest request) {
        String email = InputSanitizer.normalizeEmail(request.email());
        String otp = InputSanitizer.sanitizeSingleLine(request.otp());

        otpService.verifyOtp(email, OtpService.Purpose.ADMIN_LOGIN, otp);

        Admin admin = adminRepository.findByEmailIgnoreCase(email)
                .filter(a -> "ACTIVE".equals(a.getStatus()))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Administrator account is unavailable."));

        String token = jwtService.generateToken(admin.getId(), admin.getName(), "ADMIN");
        return new AuthTokenResponse(
                token,
                jwtService.getExpirationMs() / 1000,
                admin.getId(),
                admin.getName(),
                "ADMIN"
        );
    }

    private void ensureNotTemporarilyLocked(String key) {
        LoginAttemptState state = loginAttempts.get(key);
        if (state != null && state.lockedUntil != null && Instant.now().isBefore(state.lockedUntil)) {
            throw new ApiException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Too many failed login attempts. Please try again later."
            );
        }
    }

    private void recordFailedAttempt(String key) {
        Instant now = Instant.now();
        loginAttempts.compute(key, (k, state) -> {
            if (state == null || (state.lockedUntil != null && now.isAfter(state.lockedUntil))) {
                return new LoginAttemptState(1, null);
            }
            int next = state.failures + 1;
            Instant lockUntil = next >= loginMaxAttempts ? now.plusSeconds(loginLockMinutes * 60L) : null;
            return new LoginAttemptState(next, lockUntil);
        });
    }

    private String maskEmail(String email) {
        int at = email.indexOf('@');
        if (at <= 1) {
            return "***" + email.substring(Math.max(0, at));
        }
        return email.charAt(0) + "***" + email.charAt(at - 1) + email.substring(at);
    }

    private record LoginAttemptState(int failures, Instant lockedUntil) {
    }
}
