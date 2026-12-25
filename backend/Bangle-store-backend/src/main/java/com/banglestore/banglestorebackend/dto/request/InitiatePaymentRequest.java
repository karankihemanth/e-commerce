package com.banglestore.banglestorebackend.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record InitiatePaymentRequest(
        @NotBlank(message = "Order ID is required")
        @Pattern(regexp = "^ORD-[A-Za-z0-9-]{4,46}$", message = "Invalid order ID format")
        String orderId
) {
}
