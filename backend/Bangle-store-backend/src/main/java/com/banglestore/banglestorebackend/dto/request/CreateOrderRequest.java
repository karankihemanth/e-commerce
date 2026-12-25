package com.banglestore.banglestorebackend.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateOrderRequest(
        @Size(max = 120)
        String deliveryName,

        @Pattern(regexp = "^$|\\+?[0-9\\s()-]{10,20}$", message = "Invalid delivery phone number")
        String deliveryPhone,

        @Size(max = 300)
        String deliveryAddressLine,

        @Size(max = 300)
        String deliveryAddressLine2,

        @Size(max = 100)
        String deliveryCity,

        @Size(max = 100)
        String deliveryState,

        @Pattern(regexp = "^$|[A-Za-z0-9 -]{4,12}$", message = "Invalid postal code")
        String deliveryPostalCode,

        @Pattern(regexp = "^$|[A-Za-z]{2}$", message = "Use 2-letter ISO country code")
        String deliveryCountryCode
) {
}
