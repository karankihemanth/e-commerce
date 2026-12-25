package com.banglestore.banglestorebackend.dto.response;

import java.math.BigDecimal;
import java.util.List;

public record CartResponse(
        String cartId,
        String guestToken,
        List<CartItemResponse> items,
        int totalItems,
        BigDecimal subtotal,
        BigDecimal deliveryFee,
        BigDecimal discountAmount,
        BigDecimal totalAmount
) {
}
