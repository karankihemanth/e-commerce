package com.banglestore.banglestorebackend.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record UpdateOrderStatusRequest(
        @NotBlank(message = "Order status is required")
        @Pattern(
                regexp = "^(PROCESSING|PACKED|SHIPPED|DELIVERED|CANCELLED|REFUND_PENDING|REFUNDED)$",
                message = "Unsupported target order status"
        )
        String status
) {
}
