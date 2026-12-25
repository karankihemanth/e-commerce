package com.banglestore.banglestorebackend.repository;

import com.banglestore.banglestorebackend.entity.Customer;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CustomerRepository extends JpaRepository<Customer, String> {
    Optional<Customer> findByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCase(String email);
    boolean existsByPhone(String phone);
    Page<Customer> findByStatusNotOrderByCreatedAtDesc(String status, Pageable pageable);
    long countByStatus(String status);
}
