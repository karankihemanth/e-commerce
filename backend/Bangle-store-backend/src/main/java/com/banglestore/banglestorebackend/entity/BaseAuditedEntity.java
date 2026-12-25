package com.banglestore.banglestorebackend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;

import java.time.OffsetDateTime;

@MappedSuperclass
public abstract class BaseAuditedEntity {

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime updatedAt;

    @Column(name = "created_by_type", nullable = false, length = 16, insertable = false, updatable = false)
    private String createdByType;

    @Column(name = "created_by_id", length = 50, insertable = false, updatable = false)
    private String createdById;

    @Column(name = "changed_by_type", nullable = false, length = 16, insertable = false, updatable = false)
    private String changedByType;

    @Column(name = "changed_by_id", length = 50, insertable = false, updatable = false)
    private String changedById;

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }

    public String getCreatedByType() {
        return createdByType;
    }

    public String getCreatedById() {
        return createdById;
    }

    public String getChangedByType() {
        return changedByType;
    }

    public String getChangedById() {
        return changedById;
    }
}
