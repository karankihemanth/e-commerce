package com.banglestore.banglestorebackend.repository;

import com.banglestore.banglestorebackend.entity.InventoryReservation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;

public interface InventoryReservationRepository extends JpaRepository<InventoryReservation, String> {
    List<InventoryReservation> findByOrderId(String orderId);
    List<InventoryReservation> findByOrderIdAndStatus(String orderId, String status);

    @Query("SELECT r FROM InventoryReservation r WHERE r.status = 'ACTIVE' AND r.expiresAt < :now")
    List<InventoryReservation> findExpiredActive(@Param("now") OffsetDateTime now);
}
