package com.banglestore.banglestorebackend.repository;

import com.banglestore.banglestorebackend.entity.IdempotencyKey;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface IdempotencyKeyRepository extends JpaRepository<IdempotencyKey, String> {
    Optional<IdempotencyKey> findByCustomerIdAndOperationScopeAndIdempotencyKeyHash(
            String customerId, String operationScope, String idempotencyKeyHash);
}
