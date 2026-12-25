package com.banglestore.banglestorebackend.service;

import com.banglestore.banglestorebackend.entity.Order;
import com.banglestore.banglestorebackend.exception.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;

@Component
public class CashfreePaymentGateway implements PaymentGateway {

    private static final Logger log = LoggerFactory.getLogger(CashfreePaymentGateway.class);

    private final String baseUrl;
    private final String apiVersion;
    private final String appId;
    private final String secretKey;
    private final String webhookSecret;
    private final String returnUrl;
    private final String notifyUrl;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public CashfreePaymentGateway(
            @Value("${app.payment.cashfree.base-url:https://sandbox.cashfree.com/pg}") String baseUrl,
            @Value("${app.payment.cashfree.api-version:2023-08-01}") String apiVersion,
            @Value("${app.payment.cashfree.app-id:}") String appId,
            @Value("${app.payment.cashfree.secret-key:}") String secretKey,
            @Value("${app.payment.cashfree.webhook-secret:}") String webhookSecret,
            @Value("${app.payment.cashfree.return-url:}") String returnUrl,
            @Value("${app.payment.cashfree.notify-url:}") String notifyUrl,
            ObjectMapper objectMapper
    ) {
        this.baseUrl = baseUrl;
        this.apiVersion = apiVersion;
        this.appId = appId;
        this.secretKey = secretKey;
        this.webhookSecret = webhookSecret;
        this.returnUrl = returnUrl;
        this.notifyUrl = notifyUrl;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    @Override
    public String providerName() {
        return "CASHFREE";
    }

    @Override
    public boolean isConfigured() {
        return appId != null && !appId.isBlank()
                && secretKey != null && !secretKey.isBlank();
    }

    @Override
    public GatewayOrderResult createOrder(Order order, String providerOrderId, String idempotencyKey) {
        ensureConfigured();
        try {
            Map<String, Object> body = Map.of(
                    "order_id", providerOrderId,
                    "order_amount", order.getTotalAmount(),
                    "order_currency", "INR",
                    "customer_details", Map.of(
                            "customer_id", order.getCustomer().getId(),
                            "customer_name", order.getDeliveryName(),
                            "customer_email", order.getCustomer().getEmail(),
                            "customer_phone", order.getDeliveryPhone()
                    ),
                    "order_meta", Map.of(
                            "return_url", returnUrl,
                            "notify_url", notifyUrl
                    )
            );
            String json = objectMapper.writeValueAsString(body);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/orders"))
                    .timeout(Duration.ofSeconds(15))
                    .header("Content-Type", "application/json")
                    .header("x-client-id", appId)
                    .header("x-client-secret", secretKey)
                    .header("x-api-version", apiVersion)
                    .header("x-idempotency-key", idempotencyKey)
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.error("Cashfree order creation failed with HTTP {}", response.statusCode());
                throw new ApiException(HttpStatus.BAD_GATEWAY, "Unable to initiate payment with Cashfree.");
            }
            JsonNode node = objectMapper.readTree(response.body());
            String sessionId = node.path("payment_session_id").asString("");
            if (sessionId.isBlank()) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "Payment gateway returned an incomplete session.");
            }
            return new GatewayOrderResult(providerOrderId, sessionId, response.body());
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Cashfree communication error during order creation: {}", ex.getClass().getSimpleName());
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Payment gateway is temporarily unreachable.");
        }
    }

    @Override
    public GatewayPaymentStatus fetchOrderStatus(String providerOrderId) {
        ensureConfigured();
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/orders/" + providerOrderId + "/payments"))
                    .timeout(Duration.ofSeconds(15))
                    .header("x-client-id", appId)
                    .header("x-client-secret", secretKey)
                    .header("x-api-version", apiVersion)
                    .GET()
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "Unable to verify payment status with Cashfree.");
            }

            JsonNode array = objectMapper.readTree(response.body());
            if (array.isArray()) {
                for (JsonNode item : array) {
                    String status = item.path("payment_status").asString("").toUpperCase();
                    if ("SUCCESS".equals(status)) {
                        return new GatewayPaymentStatus(
                                providerOrderId,
                                item.path("cf_payment_id").asString(""),
                                "SUCCESS",
                                item.path("payment_amount").decimalValue(),
                                item.path("payment_currency").asString("INR"),
                                response.body()
                        );
                    }
                }
                if (array.size() > 0) {
                    JsonNode latest = array.get(0);
                    return new GatewayPaymentStatus(
                            providerOrderId,
                            latest.path("cf_payment_id").asString(""),
                            mapStatus(latest.path("payment_status").asString("")),
                            latest.path("payment_amount").decimalValue(),
                            latest.path("payment_currency").asString("INR"),
                            response.body()
                    );
                }
            }
            return new GatewayPaymentStatus(providerOrderId, null, "PENDING", BigDecimal.ZERO, "INR", response.body());
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Payment verification service is temporarily unreachable.");
        }
    }

    @Override
    public WebhookEvent parseAndVerifyWebhook(String rawBody, String signatureHeader, String timestampHeader) {
        String effectiveSecret = (webhookSecret != null && !webhookSecret.isBlank()) ? webhookSecret : secretKey;
        if (effectiveSecret == null || effectiveSecret.isBlank()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Payment webhook verification is not configured.");
        }
        if (signatureHeader == null || signatureHeader.isBlank() || timestampHeader == null || timestampHeader.isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Missing webhook signature headers.");
        }
        if (!verifyHmacBase64(timestampHeader + rawBody, signatureHeader, effectiveSecret)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid webhook signature.");
        }

        try {
            JsonNode root = objectMapper.readTree(rawBody);
            JsonNode data = root.path("data");
            String orderId = data.path("order").path("order_id").asString("");
            JsonNode payment = data.path("payment");
            String paymentId = payment.path("cf_payment_id").asString("");
            String rawStatus = payment.path("payment_status").asString("");
            BigDecimal amount = payment.path("payment_amount").decimalValue();
            String currency = payment.path("payment_currency").asString("");

            if (orderId.isBlank() || amount == null || currency.isBlank()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Malformed webhook payload.");
            }
            return new WebhookEvent(orderId, paymentId, mapStatus(rawStatus), amount, currency, rawBody);
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Malformed webhook JSON.");
        }
    }

    @Override
    public void initiateRefund(String providerOrderId, String refundId, BigDecimal amount, String reason) {
        ensureConfigured();
        try {
            Map<String, Object> body = Map.of(
                    "refund_amount", amount,
                    "refund_id", refundId,
                    "refund_note", reason == null ? "Order refund" : reason
            );
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/orders/" + providerOrderId + "/refunds"))
                    .timeout(Duration.ofSeconds(15))
                    .header("Content-Type", "application/json")
                    .header("x-client-id", appId)
                    .header("x-client-secret", secretKey)
                    .header("x-api-version", apiVersion)
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.error("Cashfree refund failed with HTTP {}", response.statusCode());
                throw new ApiException(HttpStatus.BAD_GATEWAY, "Unable to process refund with Cashfree.");
            }
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Payment gateway unreachable for refund.");
        }
    }

    public static boolean verifyHmacBase64(String signedPayload, String providedSignature, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String expected = Base64.getEncoder().encodeToString(
                    mac.doFinal(signedPayload.getBytes(StandardCharsets.UTF_8))
            );
            return MessageDigest.isEqual(
                    expected.getBytes(StandardCharsets.UTF_8),
                    providedSignature.trim().getBytes(StandardCharsets.UTF_8)
            );
        } catch (Exception ex) {
            return false;
        }
    }

    private String mapStatus(String rawStatus) {
        return switch (rawStatus == null ? "" : rawStatus.toUpperCase()) {
            case "SUCCESS" -> "SUCCESS";
            case "FAILED", "USER_DROPPED", "VOID" -> "FAILED";
            case "EXPIRED" -> "EXPIRED";
            default -> "PENDING";
        };
    }

    private void ensureConfigured() {
        if (!isConfigured()) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Payment gateway credentials are not configured. Set CASHFREE_APP_ID and CASHFREE_SECRET_KEY."
            );
        }
    }
}
