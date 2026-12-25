package com.banglestore.banglestorebackend.dto.response;

import java.time.OffsetDateTime;

public record CustomerResponse(
        String id,
        String name,
        String email,
        String phone,
        boolean phoneVerified,
        String addressLine,
        String addressLine2,
        String city,
        String state,
        String postalCode,
        String countryCode,
        String status,
        OffsetDateTime createdAt
) {
}
