package com.banglestore.banglestorebackend.dto.response;

public record AdminOtpChallengeResponse(
        boolean otpRequired,
        String email,
        int expiresInMinutes
) {
}
