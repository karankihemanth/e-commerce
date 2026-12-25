package com.banglestore.banglestorebackend.repository;

import com.banglestore.banglestorebackend.entity.Product;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, String> {

    Optional<Product> findByIdAndStatus(String id, String status);

    @Query("""
        SELECT p FROM Product p
        WHERE p.status = 'ACTIVE'
          AND (:availableOnly = false OR p.stockQuantity > 0)
          AND (:hasCategory = false OR p.category = :category)
          AND (:hasQuery = false
               OR LOWER(p.name) LIKE :pattern ESCAPE '!'
               OR LOWER(COALESCE(p.description, '')) LIKE :pattern ESCAPE '!')
        """)
    Page<Product> searchStorefront(
            @Param("hasCategory") boolean hasCategory,
            @Param("category") String category,
            @Param("hasQuery") boolean hasQuery,
            @Param("pattern") String pattern,
            @Param("availableOnly") boolean availableOnly,
            Pageable pageable);

    @Query("""
        SELECT p FROM Product p
        WHERE (:hasStatus = false OR p.status = :status)
          AND (:hasCategory = false OR p.category = :category)
          AND (:hasQuery = false OR LOWER(p.name) LIKE :pattern ESCAPE '!')
        """)
    Page<Product> searchAdmin(
            @Param("hasStatus") boolean hasStatus,
            @Param("status") String status,
            @Param("hasCategory") boolean hasCategory,
            @Param("category") String category,
            @Param("hasQuery") boolean hasQuery,
            @Param("pattern") String pattern,
            Pageable pageable);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE Product p
        SET p.stockQuantity = p.stockQuantity - :qty,
            p.version = p.version + 1
        WHERE p.id = :productId
          AND p.status = 'ACTIVE'
          AND p.stockQuantity >= :qty
          AND p.version = :expectedVersion
        """)
    int atomicReserveStock(
            @Param("productId") String productId,
            @Param("qty") int qty,
            @Param("expectedVersion") long expectedVersion);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE Product p
        SET p.stockQuantity = p.stockQuantity + :qty,
            p.version = p.version + 1
        WHERE p.id = :productId
        """)
    int restoreStock(@Param("productId") String productId, @Param("qty") int qty);

    long countByStatus(String status);
    long countByStatusAndStockQuantityLessThanEqual(String status, int threshold);
    List<Product> findTop5ByStatusOrderByCreatedAtDesc(String status);
    List<Product> findTop6ByStatusAndStockQuantityGreaterThanOrderByCreatedAtDesc(String status, int minStock);
}
