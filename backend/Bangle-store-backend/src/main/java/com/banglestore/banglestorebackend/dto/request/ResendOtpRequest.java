package com.banglestore.banglestorebackend.dto.request;

import com.banglestore.banglestorebackend.service.OtpService;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ResendOtpRequest(
        @NotBlank(message = "Email is required")
        @Email(message = "Enter a valid email address")
        @Size(max = 254)
        String email,

        @NotNull(message = "Purpose is required")
        OtpService.Purpose purpose
) {
}
