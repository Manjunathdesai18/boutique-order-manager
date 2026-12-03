package com.boutique.manager.repository;

import com.boutique.manager.model.Customer;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CustomerRepository extends JpaRepository<Customer, Long> {

    boolean existsByPhone(String phone);

    Optional<Customer> findByPhone(String phone);

    @Query("SELECT c FROM Customer c WHERE LOWER(c.name) LIKE LOWER(CONCAT('%', :query, '%')) " +
           "OR c.phone LIKE CONCAT('%', :query, '%') ORDER BY c.createdAt DESC")
    List<Customer> searchByNameOrPhone(@Param("query") String query);

    @Query("SELECT c FROM Customer c WHERE LOWER(c.name) LIKE LOWER(CONCAT('%', :query, '%')) " +
           "OR c.phone LIKE CONCAT('%', :query, '%')")
    Page<Customer> searchByNameOrPhonePaged(@Param("query") String query, Pageable pageable);

    List<Customer> findAllByOrderByCreatedAtDesc();

    Page<Customer> findAllByOrderByCreatedAtDesc(Pageable pageable);
}
