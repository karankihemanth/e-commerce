package com.banglestore.banglestorebackend.dto.request;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record ProductRequest(
        @NotBlank(message = "Product name is required")
        @Size(min = 2, max = 180)
        String name,

        @Size(max = 3000)
        String description,

        @NotBlank(message = "Category is required")
        @Pattern(regexp = "^(REGULAR|PREMIUM|THREAD_ART)$", message = "Category must be THREAD_ART, REGULAR, or PREMIUM")
        String category,

        @NotNull(message = "Price is required")
        @DecimalMin(value = "1.00", message = "Price must be at least 1.00")
        @DecimalMax(value = "1000000.00", message = "Price exceeds allowed limit")
        @Digits(integer = 10, fraction = 2)
        BigDecimal price,

        @NotNull(message = "Stock quantity is required")
        @Min(value = 0, message = "Stock cannot be negative")
        @Max(value = 100000, message = "Stock exceeds allowed limit")
        Integer stockQuantity,

        @Pattern(regexp = "^(ACTIVE|DRAFT|DELETED)$", message = "Status must be ACTIVE, DRAFT, or DELETED")
        String status
) {
}
