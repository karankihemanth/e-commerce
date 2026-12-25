package com.banglestore.banglestorebackend.dto.response;

import java.math.BigDecimal;
import java.util.List;

public record CartItemResponse(
        String id,
        String productId,
        String productName,
        String category,
        BigDecimal unitPrice,
        Integer quantity,
        BigDecimal lineTotal,
        Integer availableStock,
        String primaryImageUrl
) {
}
