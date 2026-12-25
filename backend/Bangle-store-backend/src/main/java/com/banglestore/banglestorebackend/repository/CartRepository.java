package com.banglestore.banglestorebackend.repository;

import com.banglestore.banglestorebackend.entity.Cart;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CartRepository extends JpaRepository<Cart, String> {
    Optional<Cart> findByCustomerIdAndStatus(String customerId, String status);
    Optional<Cart> findByGuestTokenHashAndStatus(String guestTokenHash, String status);
}
