package com.banglestore.banglestorebackend.dto.response;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public record ProductResponse(
        String id,
        String name,
        String description,
        String category,
        BigDecimal price,
        Integer stockQuantity,
        boolean available,
        List<String> images,
        List<String> imageUrls,
        Long version,
        String status,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
