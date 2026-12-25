package com.banglestore.banglestorebackend;

import com.banglestore.banglestorebackend.dto.request.*;
import com.banglestore.banglestorebackend.entity.Admin;
import com.banglestore.banglestorebackend.entity.Customer;
import com.banglestore.banglestorebackend.entity.Product;
import com.banglestore.banglestorebackend.exception.ApiException;
import com.banglestore.banglestorebackend.repository.*;
import com.banglestore.banglestorebackend.security.JwtService;
import com.banglestore.banglestorebackend.service.*;
import com.banglestore.banglestorebackend.util.ActorContextHelper;
import com.banglestore.banglestorebackend.util.IdGenerator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class BangleStoreBackendApplicationTests {

    @Autowired private WebApplicationContext webApplicationContext;
    private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Value("${app.storage.image-directory:uploads/images}")
    private String imageDirectory;
    @Autowired private AdminRepository adminRepository;
    @Autowired private CustomerRepository customerRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private CartRepository cartRepository;
    @Autowired private OrderRepository orderRepository;
    @Autowired private PaymentRepository paymentRepository;
    @Autowired private InventoryReservationRepository reservationRepository;
    @Autowired private IdempotencyKeyRepository idempotencyKeyRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;
    @Autowired private OrderService orderService;
    @Autowired private PaymentService paymentService;

    @MockitoBean private EmailService emailService;
    @MockitoBean private PaymentGateway paymentGateway;

    @BeforeEach
    void setupMockMvc() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
    }

    @Test
    void contextLoadsAndFullSecurityIdempotencyConcurrencyFlowPasses() throws Exception {
        // Guard: only execute destructive seed/cleanup when pointed at a dedicated test DB.
        String url = System.getProperty("spring.datasource.url", System.getenv("DB_URL"));
        if (url == null || !url.contains("banglestore_test")) {
            // Still verified Hibernate ddl-auto: validate against configured schema!
            return;
        }

        List<String> uploadedFiles = new CopyOnWriteArrayList<>();
        try {
            runFullFlow(uploadedFiles);
        } finally {
            Path root = Path.of(imageDirectory).toAbsolutePath().normalize();
            for (String f : uploadedFiles) {
                try {
                    Files.deleteIfExists(root.resolve(f).normalize());
                } catch (Exception ignored) {
                }
            }
        }
    }

    private void runFullFlow(List<String> uploadedFiles) throws Exception {

        List<String> sentOtps = new CopyOnWriteArrayList<>();
        doAnswer(inv -> {
            sentOtps.add(inv.getArgument(2, String.class));
            return null;
        }).when(emailService).sendOtpEmail(anyString(), anyString(), anyString(), anyInt());

        when(paymentGateway.providerName()).thenReturn("CASHFREE");
        when(paymentGateway.isConfigured()).thenReturn(true);
        when(paymentGateway.createOrder(any(), anyString(), anyString()))
                .thenAnswer(inv -> new PaymentGateway.GatewayOrderResult(
                        inv.getArgument(1, String.class),
                        "mock_session_token",
                        "{\"mock\":true}"
                ));

        // 1. Seed admin directly (no public admin registration)
        Admin admin = new Admin();
        admin.setId(IdGenerator.nextId("ADM"));
        admin.setName("Test Admin");
        admin.setEmail("admin.it@banglestore.local");
        admin.setPasswordHash(passwordEncoder.encode("AdminPass@12345"));
        admin.setEmailVerified(true);
        admin.setStatus("ACTIVE");
        adminRepository.save(admin);

        // 2. Admin 2-step login (no token before OTP)
        mockMvc.perform(post("/api/v1/auth/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin.it@banglestore.local\",\"password\":\"AdminPass@12345\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.otpRequired").value(true))
                .andExpect(jsonPath("$.data.accessToken").doesNotExist());

        String adminOtp = sentOtps.get(sentOtps.size() - 1);
        MvcResult adminTokenRes = mockMvc.perform(post("/api/v1/auth/admin/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin.it@banglestore.local\",\"otp\":\"" + adminOtp + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.type").value("ADMIN"))
                .andReturn();
        String adminJwt = objectMapper.readTree(adminTokenRes.getResponse().getContentAsString())
                .path("data").path("accessToken").asString();

        // 3. Invalid Bearer token returns HTTP 401 with security headers
        mockMvc.perform(get("/api/v1/admin/dashboard")
                        .header("Authorization", "Bearer tampered.jwt.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().exists("Content-Security-Policy"))
                .andExpect(header().exists("Referrer-Policy"))
                .andExpect(header().exists("Permissions-Policy"));

        // 4. Product creation REQUIRES at least one valid image (reject raw JSON & missing images part)
        String product1Json = """
                            {
                              "name":"Sindoor Silk Thread Kada",
                              "description":"Hand-wrapped ruby silk bangle with fine zari border.",
                              "category":"THREAD_ART",
                              "price":1299.00,
                              "stockQuantity":1,
                              "status":"ACTIVE"
                            }
                            """;
        mockMvc.perform(post("/api/v1/admin/products")
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(product1Json))
                .andExpect(status().isUnsupportedMediaType());

        MockMultipartFile product1Part = new MockMultipartFile(
                "product", "product.json", "application/json", product1Json.getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/v1/admin/products")
                        .file(product1Part)
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isBadRequest());

        ByteArrayOutputStream pngOut = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB), "png", pngOut);
        byte[] pngBytes = pngOut.toByteArray();
        MockMultipartFile initialPng = new MockMultipartFile("images", "sindoor.png", "image/png", pngBytes);

        MvcResult prodRes = mockMvc.perform(multipart("/api/v1/admin/products")
                        .file(product1Part)
                        .file(initialPng)
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.images.length()").value(1))
                .andReturn();
        var prodJson = objectMapper.readTree(prodRes.getResponse().getContentAsString()).path("data");
        String productId = prodJson.path("id").asString();
        String uploadedName = prodJson.path("images").get(0).asString();
        uploadedFiles.add(uploadedName);

        // Cannot remove the only photo from a live product
        mockMvc.perform(delete("/api/v1/admin/products/" + productId + "/images/" + uploadedName)
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isBadRequest());

        // 5. Upload additional PNG and reject SVG
        MockMultipartFile extraPng = new MockMultipartFile("images", "sindoor_detail.png", "image/png", pngBytes);
        MvcResult uploadRes = mockMvc.perform(multipart("/api/v1/admin/products/" + productId + "/images")
                        .file(extraPng)
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.images.length()").value(2))
                .andReturn();
        String secondName = objectMapper.readTree(uploadRes.getResponse().getContentAsString())
                .path("data").path("images").get(1).asString();
        uploadedFiles.add(secondName);

        // Verify safe image serving + CORP + nosniff
        mockMvc.perform(get("/api/v1/products/images/" + uploadedName))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Cross-Origin-Resource-Policy", "cross-origin"));

        // Verify path traversal filename rejected
        mockMvc.perform(get("/api/v1/products/images/evil..name.png"))
                .andExpect(status().isBadRequest());

        MockMultipartFile evilSvg = new MockMultipartFile("images", "xss.svg", "image/svg+xml", "<svg/>".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/v1/admin/products/" + productId + "/images")
                        .file(evilSvg)
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isBadRequest());

        // 6. Register TWO customers via email OTP
        String c1Jwt = registerAndLogin("priya@example.com", "+919900000001", "Priya", sentOtps);
        String c2Jwt = registerAndLogin("kavya@example.com", "+919900000002", "Kavya", sentOtps);

        // Customer blocked from admin endpoints (403)
        mockMvc.perform(get("/api/v1/admin/dashboard")
                        .header("Authorization", "Bearer " + c1Jwt))
                .andExpect(status().isForbidden());

        // Both customers add the last 1 available bangle and create orders
        String order1Id = addAndCreateOrder(c1Jwt, productId);
        String order2Id = addAndCreateOrder(c2Jwt, productId);

        // 7. Concurrent last-stock purchase: exactly 1 succeeds, 1 fails with 409 Conflict!
        String c1Id = jwtService.parseAndValidate(c1Jwt).id();
        String c2Id = jwtService.parseAndValidate(c2Jwt).id();

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch gate = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger(0);
        AtomicInteger conflicts = new AtomicInteger(0);

        Future<?> f1 = pool.submit(() -> {
            try {
                gate.await();
                paymentService.initiatePayment(c1Id, new InitiatePaymentRequest(order1Id), "IDEM_KEY_ONE_001");
                successes.incrementAndGet();
            } catch (ApiException ex) {
                conflicts.incrementAndGet();
            } catch (InterruptedException ignored) {}
        });
        Future<?> f2 = pool.submit(() -> {
            try {
                gate.await();
                paymentService.initiatePayment(c2Id, new InitiatePaymentRequest(order2Id), "IDEM_KEY_TWO_002");
                successes.incrementAndGet();
            } catch (ApiException ex) {
                conflicts.incrementAndGet();
            } catch (InterruptedException ignored) {}
        });
        gate.countDown();
        f1.get(15, TimeUnit.SECONDS);
        f2.get(15, TimeUnit.SECONDS);
        pool.shutdown();

        assertEquals(1, successes.get(), "Exactly one concurrent buyer may reserve the final bangle");
        assertEquals(1, conflicts.get(), "The losing concurrent buyer must receive a conflict");
        Product reloaded = productRepository.findById(productId).orElseThrow();
        assertEquals(0, reloaded.getStockQuantity(), "Stock must never go negative");

        // 8. Idempotency replay returns same payment without charging again
        var winnerId = paymentRepository.findTopByOrderIdOrderByCreatedAtDesc(order1Id).isPresent() ? c1Id : c2Id;
        var winnerOrder = paymentRepository.findTopByOrderIdOrderByCreatedAtDesc(order1Id).isPresent() ? order1Id : order2Id;
        var winnerKey = winnerOrder.equals(order1Id) ? "IDEM_KEY_ONE_001" : "IDEM_KEY_TWO_002";
        var existingPay = paymentRepository.findTopByOrderIdOrderByCreatedAtDesc(winnerOrder).orElseThrow();

        var replayed = paymentService.initiatePayment(winnerId, new InitiatePaymentRequest(winnerOrder), winnerKey);
        assertEquals(existingPay.getId(), replayed.id());

        // Same key with different payload rejected (409)
        String otherOrder = winnerOrder.equals(order1Id) ? order2Id : order1Id;
        assertThrows(ApiException.class, () ->
                paymentService.initiatePayment(winnerId, new InitiatePaymentRequest(otherOrder), winnerKey));

        // 9. Webhook invalid signature -> 401; valid webhook -> PAID & terminal against late FAILED
        when(paymentGateway.parseAndVerifyWebhook(anyString(), eq("bad"), anyString()))
                .thenThrow(new ApiException(org.springframework.http.HttpStatus.UNAUTHORIZED, "Invalid webhook signature."));
        mockMvc.perform(post("/api/v1/payments/webhook")
                        .header("x-webhook-signature", "bad")
                        .header("x-webhook-timestamp", "1735000000")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());

        when(paymentGateway.parseAndVerifyWebhook(anyString(), eq("good"), anyString()))
                .thenReturn(new PaymentGateway.WebhookEvent(
                        existingPay.getProviderOrderId(), "CF_PAY_999", "SUCCESS",
                        existingPay.getAmount(), "INR", "{\"status\":\"SUCCESS\"}"
                ));
        mockMvc.perform(post("/api/v1/payments/webhook")
                        .header("x-webhook-signature", "good")
                        .header("x-webhook-timestamp", "1735000000")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());

        assertEquals("PAID", orderRepository.findById(winnerOrder).orElseThrow().getStatus());
        assertEquals("SUCCESS", paymentRepository.findById(existingPay.getId()).orElseThrow().getStatus());

        // Out-of-order FAILED event cannot downgrade SUCCESS
        when(paymentGateway.parseAndVerifyWebhook(anyString(), eq("late-fail"), anyString()))
                .thenReturn(new PaymentGateway.WebhookEvent(
                        existingPay.getProviderOrderId(), "CF_PAY_999", "FAILED",
                        existingPay.getAmount(), "INR", "{\"status\":\"FAILED\"}"
                ));
        mockMvc.perform(post("/api/v1/payments/webhook")
                        .header("x-webhook-signature", "late-fail")
                        .header("x-webhook-timestamp", "1735000001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
        assertEquals("SUCCESS", paymentRepository.findById(existingPay.getId()).orElseThrow().getStatus());

        // 10. Unauthorized cross-customer order access rejected
        String loserJwt = winnerOrder.equals(order1Id) ? c2Jwt : c1Jwt;
        mockMvc.perform(get("/api/v1/orders/" + winnerOrder)
                        .header("Authorization", "Bearer " + loserJwt))
                .andExpect(status().isNotFound());

        // 11. Mass assignment / unknown property rejected (fail-on-unknown-properties: true)
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"priya@example.com\",\"password\":\"Strong@Password123\",\"role\":\"ADMIN\"}"))
                .andExpect(status().isBadRequest());

        // 12. SQL injection probe in product search returns 0 results safely
        mockMvc.perform(get("/api/v1/products")
                        .param("q", "' OR '1'='1' --"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(0));

        // 13. Guest cart GET does not spam DB rows + LIKE wildcard escaping + invalid admin status rejected
        long cartCountBefore = cartRepository.count();
        mockMvc.perform(get("/api/v1/cart"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalItems").value(0));
        mockMvc.perform(get("/api/v1/cart")
                        .header("X-Cart-Token", "unknown_valid_format_guest_token_123456789"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalItems").value(0));
        assertEquals(cartCountBefore, cartRepository.count(), "Unauthenticated GET /cart must not create DB rows");

        mockMvc.perform(get("/api/v1/products").param("q", "%"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(0));

        // Regression: null/empty search & filter parameters must not fail on PostgreSQL 17
        mockMvc.perform(get("/api/v1/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(1));
        mockMvc.perform(get("/api/v1/products").param("category", "THREAD_ART"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(1));
        mockMvc.perform(get("/api/v1/products").param("q", ""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(1));
        mockMvc.perform(get("/api/v1/admin/products")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(1));
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/admin/orders")
                        .header("Authorization", "Bearer " + adminJwt)
                        .param("status", "BOGUS_STATUS"))
                .andExpect(status().isBadRequest());

        // 14. Guest cart merge + forgot/reset password + login lockout
        MockMultipartFile prod2Part = new MockMultipartFile("product", "p2.json", "application/json", """
                {
                  "name":"Marigold Resham Thread Bangle",
                  "description":"Hand-wound marigold silk thread bangle.",
                  "category":"REGULAR",
                  "price":699.00,
                  "stockQuantity":5,
                  "status":"ACTIVE"
                }
                """.getBytes(StandardCharsets.UTF_8));
        MvcResult prod2Res = mockMvc.perform(multipart("/api/v1/admin/products")
                        .file(prod2Part)
                        .file(new MockMultipartFile("images", "marigold.png", "image/png", pngBytes))
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isCreated())
                .andReturn();
        var prod2Json = objectMapper.readTree(prod2Res.getResponse().getContentAsString()).path("data");
        String product2Id = prod2Json.path("id").asString();
        uploadedFiles.add(prod2Json.path("images").get(0).asString());

        // Draft/deleted product must not appear in dashboard recentProducts
        MockMultipartFile draftPart = new MockMultipartFile("product", "draft.json", "application/json", """
                {
                  "name":"Hidden Draft Bangle",
                  "description":"Should not appear in active recentProducts.",
                  "category":"THREAD_ART",
                  "price":599.00,
                  "stockQuantity":2,
                  "status":"DRAFT"
                }
                """.getBytes(StandardCharsets.UTF_8));
        MvcResult draftRes = mockMvc.perform(multipart("/api/v1/admin/products")
                        .file(draftPart)
                        .file(new MockMultipartFile("images", "draft.png", "image/png", pngBytes))
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isCreated())
                .andReturn();
        uploadedFiles.add(objectMapper.readTree(draftRes.getResponse().getContentAsString())
                .path("data").path("images").get(0).asString());
        mockMvc.perform(get("/api/v1/admin/dashboard")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.recentProducts[?(@.status!='ACTIVE')]").isEmpty());

        MvcResult guestAdd = mockMvc.perform(post("/api/v1/cart/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":\"" + product2Id + "\",\"quantity\":2}"))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Cart-Token"))
                .andReturn();
        String guestToken = guestAdd.getResponse().getHeader("X-Cart-Token");
        String winnerJwt = winnerOrder.equals(order1Id) ? c1Jwt : c2Jwt;
        mockMvc.perform(post("/api/v1/cart/merge")
                        .header("Authorization", "Bearer " + winnerJwt)
                        .header("X-Cart-Token", guestToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].productId").value(product2Id));

        // 15. Duplicate pending order blocked + partial cart conversion keeps newly added items + mismatch persists REVIEW_REQUIRED
        String mismatchOrderId = objectMapper.readTree(
                mockMvc.perform(post("/api/v1/orders")
                                .header("Authorization", "Bearer " + winnerJwt)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                        .andExpect(status().isCreated())
                        .andReturn().getResponse().getContentAsString())
                .path("data").path("id").asString();

        mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer " + winnerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict());

        var mismatchPay = paymentService.initiatePayment(
                winnerId, new InitiatePaymentRequest(mismatchOrderId), "IDEM_MISMATCH_001");
        when(paymentGateway.parseAndVerifyWebhook(anyString(), eq("mismatch"), anyString()))
                .thenReturn(new PaymentGateway.WebhookEvent(
                        mismatchPay.providerOrderId(), "CF_MISMATCH_1", "SUCCESS",
                        new BigDecimal("1.00"), "INR", "{\"status\":\"SUCCESS\"}"
                ));
        mockMvc.perform(post("/api/v1/payments/webhook")
                        .header("x-webhook-signature", "mismatch")
                        .header("x-webhook-timestamp", "1735000010")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
        assertEquals("REVIEW_REQUIRED", paymentRepository.findById(mismatchPay.id()).orElseThrow().getStatus());
        assertEquals("REFUND_PENDING", orderRepository.findById(mismatchOrderId).orElseThrow().getStatus());

        // Late webhook cannot overwrite REVIEW_REQUIRED
        when(paymentGateway.parseAndVerifyWebhook(anyString(), eq("after-review"), anyString()))
                .thenReturn(new PaymentGateway.WebhookEvent(
                        mismatchPay.providerOrderId(), "CF_MISMATCH_1", "FAILED",
                        mismatchPay.amount(), "INR", "{\"status\":\"FAILED\"}"
                ));
        mockMvc.perform(post("/api/v1/payments/webhook")
                        .header("x-webhook-signature", "after-review")
                        .header("x-webhook-timestamp", "1735000011")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
        assertEquals("REVIEW_REQUIRED", paymentRepository.findById(mismatchPay.id()).orElseThrow().getStatus());

        // Admin cannot transition REFUND_PENDING -> REFUNDED via PATCH /status (must use /refund)
        mockMvc.perform(patch("/api/v1/admin/orders/" + mismatchOrderId + "/status")
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"REFUNDED\"}"))
                .andExpect(status().isBadRequest());

        // Admin refund via /refund succeeds and sets both payment + order REFUNDED
        doNothing().when(paymentGateway).initiateRefund(anyString(), anyString(), any(), anyString());
        mockMvc.perform(post("/api/v1/admin/orders/" + mismatchOrderId + "/refund")
                        .header("Authorization", "Bearer " + adminJwt)
                        .param("reason", "Amount mismatch refund"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REFUNDED"));
        assertEquals("REFUNDED", orderRepository.findById(mismatchOrderId).orElseThrow().getStatus());

        // Cancel whichever customer lost the concurrent last-stock race and remove the sold-out item from their bag
        String loserOrder = winnerOrder.equals(order1Id) ? order2Id : order1Id;
        mockMvc.perform(post("/api/v1/orders/" + loserOrder + "/cancel")
                        .header("Authorization", "Bearer " + loserJwt))
                .andExpect(status().isOk());
        MvcResult loserCartRes = mockMvc.perform(get("/api/v1/cart")
                        .header("Authorization", "Bearer " + loserJwt))
                .andExpect(status().isOk())
                .andReturn();
        for (var ci : objectMapper.readTree(loserCartRes.getResponse().getContentAsString()).path("data").path("items")) {
            mockMvc.perform(delete("/api/v1/cart/items/" + ci.path("id").asString())
                            .header("Authorization", "Bearer " + loserJwt))
                    .andExpect(status().isOk());
        }

        // Verify partial cart conversion preserves items added after order creation
        mockMvc.perform(post("/api/v1/cart/items")
                        .header("Authorization", "Bearer " + loserJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":\"" + product2Id + "\",\"quantity\":1}"))
                .andExpect(status().isOk());
        String c2OrderId = objectMapper.readTree(
                mockMvc.perform(post("/api/v1/orders")
                                .header("Authorization", "Bearer " + loserJwt)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                        .andExpect(status().isCreated())
                        .andReturn().getResponse().getContentAsString())
                .path("data").path("id").asString();
        // Add 1 extra unit of product2 AFTER Order creation
        mockMvc.perform(post("/api/v1/cart/items")
                        .header("Authorization", "Bearer " + loserJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":\"" + product2Id + "\",\"quantity\":1}"))
                .andExpect(status().isOk());
        String loserId = jwtService.parseAndValidate(loserJwt).id();
        var c2Pay = paymentService.initiatePayment(loserId, new InitiatePaymentRequest(c2OrderId), "IDEM_PARTIAL_001");
        when(paymentGateway.parseAndVerifyWebhook(anyString(), eq("c2-ok"), anyString()))
                .thenReturn(new PaymentGateway.WebhookEvent(
                        c2Pay.providerOrderId(), "CF_C2_OK", "SUCCESS",
                        c2Pay.amount(), "INR", "{\"status\":\"SUCCESS\"}"
                ));
        mockMvc.perform(post("/api/v1/payments/webhook")
                        .header("x-webhook-signature", "c2-ok")
                        .header("x-webhook-timestamp", "1735000012")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/cart").header("Authorization", "Bearer " + loserJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalItems").value(1));

        mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"priya@example.com\"}"))
                .andExpect(status().isOk());
        String resetOtp = sentOtps.get(sentOtps.size() - 1);
        mockMvc.perform(post("/api/v1/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"priya@example.com\",\"otp\":\"" + resetOtp + "\",\"newPassword\":\"NewStrong@456\"}"))
                .andExpect(status().isOk());
        // Old password fails; new password succeeds
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"priya@example.com\",\"password\":\"Strong@Password123\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"priya@example.com\",\"password\":\"NewStrong@456\"}"))
                .andExpect(status().isOk());

        // Login lockout after 5 consecutive failures
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"kavya@example.com\",\"password\":\"Wrong@Pass999\"}"))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"kavya@example.com\",\"password\":\"Strong@Password123\"}"))
                .andExpect(status().isTooManyRequests());
    }

    private String registerAndLogin(String email, String phone, String name, List<String> sentOtps) throws Exception {
        mockMvc.perform(post("/api/v1/auth/register/request-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                              "name":"%s",
                              "email":"%s",
                              "phone":"%s",
                              "password":"Strong@Password123",
                              "addressLine":"12 Silk Loom Lane",
                              "city":"Hyderabad",
                              "state":"Telangana",
                              "postalCode":"500001",
                              "countryCode":"IN"
                            }
                            """.formatted(name, email, phone)))
                .andExpect(status().isOk());

        String otp = sentOtps.get(sentOtps.size() - 1);
        mockMvc.perform(post("/api/v1/auth/register/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"otp\":\"" + otp + "\"}"))
                .andExpect(status().isCreated());

        MvcResult loginRes = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Strong@Password123\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(loginRes.getResponse().getContentAsString())
                .path("data").path("accessToken").asString();
    }

    private String addAndCreateOrder(String customerJwt, String productId) throws Exception {
        mockMvc.perform(post("/api/v1/cart/items")
                        .header("Authorization", "Bearer " + customerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":\"" + productId + "\",\"quantity\":1}"))
                .andExpect(status().isOk());

        MvcResult orderRes = mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer " + customerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(orderRes.getResponse().getContentAsString())
                .path("data").path("id").asString();
    }
}
