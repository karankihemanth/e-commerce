package com.banglestore.banglestorebackend.repository;

import com.banglestore.banglestorebackend.entity.CartItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CartItemRepository extends JpaRepository<CartItem, String> {

    @Query("SELECT ci FROM CartItem ci JOIN FETCH ci.product WHERE ci.cart.id = :cartId AND ci.status = 'ACTIVE' ORDER BY ci.createdAt ASC")
    List<CartItem> findActiveByCartId(@Param("cartId") String cartId);

    Optional<CartItem> findByIdAndCartIdAndStatus(String id, String cartId, String status);

    Optional<CartItem> findByCartIdAndProductId(String cartId, String productId);
}
