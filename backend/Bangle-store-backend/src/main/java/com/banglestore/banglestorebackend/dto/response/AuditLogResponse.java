package com.banglestore.banglestorebackend.dto.response;

import java.time.OffsetDateTime;

public record AuditLogResponse(
        String id,
        String tableName,
        String recordId,
        String action,
        String changedByType,
        String changedById,
        OffsetDateTime changedAt,
        String oldValues,
        String newValues
) {
}
