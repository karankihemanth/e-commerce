package com.banglestore.banglestorebackend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;

@Entity
@Immutable
@Table(name = "audit_logs", schema = "banglestore")
public class AuditLog {

    @Id
    @Column(name = "id", length = 50, nullable = false)
    private String id;

    @Column(name = "table_name", length = 100, nullable = false)
    private String tableName;

    @Column(name = "record_id", length = 50, nullable = false)
    private String recordId;

    @Column(name = "action", length = 12, nullable = false)
    private String action;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "old_values", columnDefinition = "jsonb")
    private String oldValues;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "new_values", columnDefinition = "jsonb")
    private String newValues;

    @Column(name = "changed_by_type", length = 16, nullable = false)
    private String changedByType;

    @Column(name = "changed_by_id", length = 50)
    private String changedById;

    @Column(name = "changed_at", nullable = false)
    private OffsetDateTime changedAt;

    @Column(name = "status", length = 16, nullable = false)
    private String status;

    public String getId() { return id; }
    public String getTableName() { return tableName; }
    public String getRecordId() { return recordId; }
    public String getAction() { return action; }
    public String getOldValues() { return oldValues; }
    public String getNewValues() { return newValues; }
    public String getChangedByType() { return changedByType; }
    public String getChangedById() { return changedById; }
    public OffsetDateTime getChangedAt() { return changedAt; }
    public String getStatus() { return status; }
}
