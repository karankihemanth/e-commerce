package com.banglestore.banglestorebackend.service;

import com.banglestore.banglestorebackend.entity.Order;

import java.math.BigDecimal;

public interface PaymentGateway {

    record GatewayOrderResult(String providerOrderId, String sessionOrPayload, String rawResponseJson) {
    }

    record GatewayPaymentStatus(
            String providerOrderId,
            String providerPaymentId,
            String status,
            BigDecimal amount,
            String currency,
            String rawResponseJson
    ) {
    }

    record WebhookEvent(
            String providerOrderId,
            String providerPaymentId,
            String status,
            BigDecimal amount,
            String currency,
            String rawPayload
    ) {
    }

    String providerName();

    boolean isConfigured();

    GatewayOrderResult createOrder(Order order, String providerOrderId, String idempotencyKey);

    GatewayPaymentStatus fetchOrderStatus(String providerOrderId);

    WebhookEvent parseAndVerifyWebhook(String rawBody, String signatureHeader, String timestampHeader);

    void initiateRefund(String providerOrderId, String refundId, BigDecimal amount, String reason);
}
