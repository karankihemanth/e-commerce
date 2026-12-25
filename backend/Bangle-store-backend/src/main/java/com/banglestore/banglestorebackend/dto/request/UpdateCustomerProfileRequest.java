package com.banglestore.banglestorebackend.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateCustomerProfileRequest(
        @NotBlank(message = "Name is required")
        @Size(min = 2, max = 120)
        @Pattern(regexp = "^[\\p{L}][\\p{L} .'-]{1,119}$", message = "Name contains invalid characters")
        String name,

        @NotBlank(message = "Mobile number is required")
        @Pattern(regexp = "^\\+?[0-9\\s()-]{10,20}$", message = "Enter a valid mobile number")
        String phone,

        @NotBlank(message = "Address line is required")
        @Size(min = 4, max = 300)
        String addressLine,

        @Size(max = 300)
        String addressLine2,

        @NotBlank(message = "City is required")
        @Size(min = 2, max = 100)
        String city,

        @NotBlank(message = "State is required")
        @Size(min = 2, max = 100)
        String state,

        @NotBlank(message = "Postal code is required")
        @Pattern(regexp = "^[A-Za-z0-9 -]{4,12}$", message = "Enter a valid postal code")
        String postalCode,

        @Pattern(regexp = "^[A-Za-z]{2}$")
        String countryCode
) {
}
