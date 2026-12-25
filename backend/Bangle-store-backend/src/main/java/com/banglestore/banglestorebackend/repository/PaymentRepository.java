package com.banglestore.banglestorebackend.repository;

import com.banglestore.banglestorebackend.entity.Payment;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, String> {
    List<Payment> findByOrderIdOrderByCreatedAtDesc(String orderId);
    Optional<Payment> findTopByOrderIdOrderByCreatedAtDesc(String orderId);
    Optional<Payment> findByProviderAndProviderOrderId(String provider, String providerOrderId);
    Page<Payment> findAllByOrderByCreatedAtDesc(Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Payment p WHERE p.id = :paymentId")
    Optional<Payment> findByIdForUpdate(@Param("paymentId") String paymentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Payment p WHERE p.order.id = :orderId ORDER BY p.createdAt DESC")
    List<Payment> findByOrderIdForUpdate(@Param("orderId") String orderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Payment p WHERE p.provider = :provider AND p.providerOrderId = :providerOrderId")
    Optional<Payment> findByProviderOrderForUpdate(
            @Param("provider") String provider,
            @Param("providerOrderId") String providerOrderId);
}
