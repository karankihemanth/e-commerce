package com.banglestore.banglestorebackend.dto.response;

public record AuthTokenResponse(
        String accessToken,
        long expiresInSeconds,
        String userId,
        String name,
        String type
) {
}
