package com.banglestore.banglestorebackend.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "Name is required")
        @Size(min = 2, max = 120, message = "Name must be between 2 and 120 characters")
        @Pattern(regexp = "^[\\p{L}][\\p{L} .'-]{1,119}$", message = "Name contains invalid characters")
        String name,

        @NotBlank(message = "Email is required")
        @Email(message = "Enter a valid email address")
        @Size(max = 254)
        String email,

        @NotBlank(message = "Mobile number is required")
        @Pattern(regexp = "^\\+?[0-9\\s()-]{10,20}$", message = "Enter a valid mobile number")
        String phone,

        @NotBlank(message = "Password is required")
        @Size(min = 10, max = 72, message = "Password must be 10 to 72 characters")
        @Pattern(
                regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z\\d\\s])\\S{10,72}$",
                message = "Password must include uppercase, lowercase, digit, and special character without spaces"
        )
        String password,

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

        @Pattern(regexp = "^[A-Za-z]{2}$", message = "Use a 2-letter ISO country code")
        String countryCode
) {
}
