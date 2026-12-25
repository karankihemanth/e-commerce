package com.banglestore.banglestorebackend.repository;

import com.banglestore.banglestorebackend.entity.AuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditLogRepository extends JpaRepository<AuditLog, String> {
    Page<AuditLog> findAllByOrderByChangedAtDesc(Pageable pageable);
    Page<AuditLog> findByTableNameOrderByChangedAtDesc(String tableName, Pageable pageable);
}
