package com.banglestore.banglestorebackend.repository;

import com.banglestore.banglestorebackend.entity.OrderItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OrderItemRepository extends JpaRepository<OrderItem, String> {
    List<OrderItem> findByOrderIdOrderByCreatedAtAsc(String orderId);
}
