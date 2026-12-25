package com.banglestore.banglestorebackend.dto.response;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record PaymentResponse(
        String id,
        String orderId,
        String orderNumber,
        String provider,
        String providerOrderId,
        String providerPaymentId,
        BigDecimal amount,
        String currency,
        String paymentSessionOrPayload,
        String status,
        OffsetDateTime paidAt,
        OffsetDateTime reservationExpiresAt,
        OffsetDateTime createdAt
) {
}
