package com.banglestore.banglestorebackend.dto.response;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public record OrderResponse(
        String id,
        String orderNumber,
        String customerId,
        BigDecimal subtotal,
        BigDecimal deliveryFee,
        BigDecimal discountAmount,
        BigDecimal totalAmount,
        String deliveryName,
        String deliveryPhone,
        String deliveryAddressLine,
        String deliveryAddressLine2,
        String deliveryCity,
        String deliveryState,
        String deliveryPostalCode,
        String deliveryCountryCode,
        String status,
        String latestPaymentId,
        String paymentStatus,
        List<OrderItemResponse> items,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
