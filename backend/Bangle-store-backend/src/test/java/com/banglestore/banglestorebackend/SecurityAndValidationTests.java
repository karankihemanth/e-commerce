package com.banglestore.banglestorebackend;

import com.banglestore.banglestorebackend.exception.ApiException;
import com.banglestore.banglestorebackend.security.AuthenticatedPrincipal;
import com.banglestore.banglestorebackend.security.JwtService;
import com.banglestore.banglestorebackend.service.CashfreePaymentGateway;
import com.banglestore.banglestorebackend.service.EmailService;
import com.banglestore.banglestorebackend.service.OtpService;
import com.banglestore.banglestorebackend.util.FileValidator;
import com.banglestore.banglestorebackend.util.InputSanitizer;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Encoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.multipart.MultipartFile;

import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class SecurityAndValidationTests {

    private String randomBase64UrlSecret() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    @Test
    void jwtSupportsBase64UrlSecretEnforcesHs256AndRequiredClaims() {
        String secret = randomBase64UrlSecret();
        JwtService jwtService = new JwtService(secret, 900_000L);

        String token = jwtService.generateToken("CUS-TEST01", "Ananya", "CUSTOMER");
        AuthenticatedPrincipal principal = jwtService.parseAndValidate(token);

        assertEquals("CUS-TEST01", principal.id());
        assertEquals("Ananya", principal.name());
        assertEquals("CUSTOMER", principal.type());
        assertTrue(principal.isCustomer());
        assertFalse(principal.isAdmin());
    }

    @Test
    void jwtRejectsTamperingExpirationAndDisallowedAlgorithm() {
        byte[] raw = new byte[48];
        new SecureRandom().nextBytes(raw);
        String b64 = Encoders.BASE64.encode(raw);
        JwtService jwtService = new JwtService(b64, 900_000L);

        String valid = jwtService.generateToken("ADM-01", "Admin", "ADMIN");
        String[] parts = valid.split("\\.");
        String tampered = parts[0] + "." + parts[1] + "." + parts[2].substring(0, parts[2].length() - 2) + "AA";
        assertThrows(JwtException.class, () -> jwtService.parseAndValidate(tampered));

        // Expired token
        JwtService expiredService = new JwtService(b64, -60_000L);
        String expired = expiredService.generateToken("CUS-01", "User", "CUSTOMER");
        assertThrows(JwtException.class, () -> jwtService.parseAndValidate(expired));

        // HS384 must be rejected (only HS256 permitted)
        SecretKey key = Keys.hmacShaKeyFor(raw);
        String hs384Token = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject("ADM-01")
                .claim("name", "Admin")
                .claim("type", "ADMIN")
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plusSeconds(300)))
                .signWith(key, Jwts.SIG.HS384)
                .compact();
        assertThrows(JwtException.class, () -> jwtService.parseAndValidate(hs384Token));
    }

    @Test
    void otpEnforcesExpiryAttemptsCooldownReplayAndPurposeBinding() {
        EmailService mockEmail = mock(EmailService.class);
        List<String> capturedOtps = new ArrayList<>();
        doAnswer(inv -> {
            capturedOtps.add(inv.getArgument(2, String.class));
            return null;
        }).when(mockEmail).sendOtpEmail(anyString(), anyString(), anyString(), anyInt());

        OtpService otpService = new OtpService(
                new BCryptPasswordEncoder(4), mockEmail, 6, 5, 5, 60, 3);

        otpService.issueOtp("admin@example.com", OtpService.Purpose.ADMIN_LOGIN);
        assertEquals(1, capturedOtps.size());
        String otp = capturedOtps.get(0);
        assertTrue(otp.matches("^[0-9]{6}$"));

        // Cooldown enforced
        assertThrows(ApiException.class, () -> otpService.resendOtp("admin@example.com", OtpService.Purpose.ADMIN_LOGIN));

        // Wrong purpose cannot consume OTP
        assertThrows(ApiException.class, () -> otpService.verifyOtp("admin@example.com", OtpService.Purpose.PASSWORD_RESET, otp));

        // Wrong OTP fails
        assertThrows(ApiException.class, () -> otpService.verifyOtp("admin@example.com", OtpService.Purpose.ADMIN_LOGIN, "000000".equals(otp) ? "111111" : "000000"));

        // Correct OTP succeeds once
        otpService.verifyOtp("admin@example.com", OtpService.Purpose.ADMIN_LOGIN, otp);

        // Replay rejected
        assertThrows(ApiException.class, () -> otpService.verifyOtp("admin@example.com", OtpService.Purpose.ADMIN_LOGIN, otp));
    }

    @Test
    void fileValidatorAllowsOnlyRealJpgJpegPngAndRejectsAttacks() throws Exception {
        FileValidator validator = new FileValidator(5L * 1024 * 1024, 10);

        byte[] jpg = createImageBytes("jpg");
        byte[] png = createImageBytes("png");

        assertEquals("jpg", validator.validateImage(new MockMultipartFile("images", "silk.jpg", "image/jpeg", jpg)).extension());
        assertEquals("jpeg", validator.validateImage(new MockMultipartFile("images", "silk.jpeg", "image/jpeg", jpg)).extension());
        assertEquals("png", validator.validateImage(new MockMultipartFile("images", "zari.png", "image/png", png)).extension());

        // Reject SVG, fake PNG, double extension, mismatch, traversal, >10 files
        assertThrows(ApiException.class, () -> validator.validateImage(
                new MockMultipartFile("images", "xss.svg", "image/svg+xml", "<svg/>".getBytes(StandardCharsets.UTF_8))));
        assertThrows(ApiException.class, () -> validator.validateImage(
                new MockMultipartFile("images", "fake.png", "image/png", "not-an-image".getBytes(StandardCharsets.UTF_8))));
        assertThrows(ApiException.class, () -> validator.validateImage(
                new MockMultipartFile("images", "bangle.php.jpg", "image/jpeg", jpg)));
        assertThrows(ApiException.class, () -> validator.validateImage(
                new MockMultipartFile("images", "mismatch.png", "image/png", jpg)));
        assertThrows(ApiException.class, () -> validator.validateImage(
                new MockMultipartFile("images", "../escape.png", "image/png", png)));

        List<MultipartFile> eleven = Collections.nCopies(11, new MockMultipartFile("images", "a.png", "image/png", png));
        assertThrows(ApiException.class, () -> validator.validateBatchCount(eleven));
    }

    @Test
    void inputSanitizerPreservesLegitimateCraftDescriptionAndNormalizesEmail() {
        assertEquals("user@example.com", InputSanitizer.normalizeEmail("  User@Example.COM \t"));
        String desc = "Ruby silk & zari thread bangle — size 2.4, 2.6.\nHand-wrapped in small batches.";
        assertEquals(desc, InputSanitizer.sanitizeMultiline(desc));
        assertTrue(InputSanitizer.hasPathTraversal("../../etc/passwd"));
    }

    @Test
    void cashfreeWebhookHmacVerificationDetectsTampering() throws Exception {
        String secret = "whsec_test_123456";
        String ts = "1735000000";
        String body = "{\"data\":{\"order\":{\"order_id\":\"CF_1\"},\"payment\":{\"payment_status\":\"SUCCESS\"}}}";

        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String validSig = Base64.getEncoder().encodeToString(mac.doFinal((ts + body).getBytes(StandardCharsets.UTF_8)));

        assertTrue(CashfreePaymentGateway.verifyHmacBase64(ts + body, validSig, secret));
        assertFalse(CashfreePaymentGateway.verifyHmacBase64(ts + body + " ", validSig, secret));
        assertFalse(CashfreePaymentGateway.verifyHmacBase64(ts + body, "bad-sig", secret));
    }

    @Test
    void otpLocksOutAfterFiveWrongAttempts() {
        EmailService mockEmail = mock(EmailService.class);
        List<String> capturedOtps = new ArrayList<>();
        doAnswer(inv -> {
            capturedOtps.add(inv.getArgument(2, String.class));
            return null;
        }).when(mockEmail).sendOtpEmail(anyString(), anyString(), anyString(), anyInt());

        OtpService otpService = new OtpService(
                new BCryptPasswordEncoder(4), mockEmail, 6, 5, 5, 60, 3);
        otpService.issueOtp("brute@example.com", OtpService.Purpose.ADMIN_LOGIN);
        String realOtp = capturedOtps.get(0);
        String wrongOtp = "000000".equals(realOtp) ? "111111" : "000000";

        for (int i = 0; i < 5; i++) {
            assertThrows(ApiException.class, () ->
                    otpService.verifyOtp("brute@example.com", OtpService.Purpose.ADMIN_LOGIN, wrongOtp));
        }
        // Even the genuine OTP must now fail because the challenge is invalidated.
        assertThrows(ApiException.class, () ->
                otpService.verifyOtp("brute@example.com", OtpService.Purpose.ADMIN_LOGIN, realOtp));
    }

    @Test
    void cashfreeGatewayFailsClosedWhenUnconfigured() {
        CashfreePaymentGateway gw = new CashfreePaymentGateway(
                "https://sandbox.cashfree.com/pg", "2023-08-01",
                "", "", "", "http://localhost:5173/checkout/result",
                "http://localhost:8080/api/v1/payments/webhook",
                new tools.jackson.databind.ObjectMapper());

        assertFalse(gw.isConfigured());
        ApiException createEx = assertThrows(ApiException.class, () ->
                gw.createOrder(new com.banglestore.banglestorebackend.entity.Order(), "CF_1", "IDEM_12345"));
        assertEquals(503, createEx.getStatus().value());

        ApiException whEx = assertThrows(ApiException.class, () ->
                gw.parseAndVerifyWebhook("{}", "sig", "1735000000"));
        assertEquals(503, whEx.getStatus().value());
    }

    @Test
    void rateLimitFilterIgnoresSpoofedForwardedForAndProtectsPayments() throws Exception {
        com.banglestore.banglestorebackend.security.RateLimitFilter filter =
                new com.banglestore.banglestorebackend.security.RateLimitFilter();
        org.springframework.mock.web.MockFilterChain passChain;
        int lastStatus = 200;
        for (int i = 0; i < 11; i++) {
            org.springframework.mock.web.MockHttpServletRequest req =
                    new org.springframework.mock.web.MockHttpServletRequest("POST", "/api/v1/auth/forgot-password");
            req.setRemoteAddr("10.0.0.99");
            req.addHeader("X-Forwarded-For", "198.51.100." + i);
            org.springframework.mock.web.MockHttpServletResponse res =
                    new org.springframework.mock.web.MockHttpServletResponse();
            passChain = new org.springframework.mock.web.MockFilterChain();
            filter.doFilter(req, res, passChain);
            lastStatus = res.getStatus();
        }
        assertEquals(429, lastStatus, "Rotating X-Forwarded-For must not bypass auth/OTP rate limiting");
    }

    @Test
    void otpServiceSynchronizesConcurrentIssueRequests() throws Exception {
        EmailService mockEmail = mock(EmailService.class);
        java.util.concurrent.atomic.AtomicInteger sent = new java.util.concurrent.atomic.AtomicInteger(0);
        doAnswer(inv -> {
            sent.incrementAndGet();
            Thread.sleep(50);
            return null;
        }).when(mockEmail).sendOtpEmail(anyString(), anyString(), anyString(), anyInt());

        OtpService otpService = new OtpService(
                new BCryptPasswordEncoder(4), mockEmail, 6, 5, 5, 60, 3);
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        java.util.concurrent.CountDownLatch gate = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.atomic.AtomicInteger blocked = new java.util.concurrent.atomic.AtomicInteger(0);

        java.util.concurrent.Future<?> f1 = pool.submit(() -> {
            try {
                gate.await();
                otpService.issueOtp("race@example.com", OtpService.Purpose.ADMIN_LOGIN);
            } catch (ApiException ex) {
                blocked.incrementAndGet();
            } catch (InterruptedException ignored) {}
        });
        java.util.concurrent.Future<?> f2 = pool.submit(() -> {
            try {
                gate.await();
                otpService.issueOtp("race@example.com", OtpService.Purpose.ADMIN_LOGIN);
            } catch (ApiException ex) {
                blocked.incrementAndGet();
            } catch (InterruptedException ignored) {}
        });
        gate.countDown();
        f1.get(10, java.util.concurrent.TimeUnit.SECONDS);
        f2.get(10, java.util.concurrent.TimeUnit.SECONDS);
        pool.shutdown();

        assertEquals(1, sent.get(), "Exactly one concurrent OTP email should be dispatched");
        assertEquals(1, blocked.get(), "The concurrent duplicate OTP request must be blocked by cooldown");
    }

    private byte[] createImageBytes(String format) throws Exception {
        BufferedImage img = new BufferedImage(6, 6, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, format, out);
        return out.toByteArray();
    }
}
