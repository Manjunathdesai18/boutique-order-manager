package com.boutique.manager.repository;

import com.boutique.manager.model.ShopOrder;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ShopOrderRepository extends JpaRepository<ShopOrder, Long> {
    boolean existsByOrderNumber(String orderNumber);
    java.util.Optional<ShopOrder> findByOrderNumber(String orderNumber);
    List<ShopOrder> findByCustomerIdOrderByCreatedAtDesc(Long customerId);
    Page<ShopOrder> findByCustomerIdOrderByCreatedAtDesc(Long customerId, Pageable pageable);
    List<ShopOrder> findByCustomerPhoneOrderByCreatedAtDesc(String customerPhone);
    Page<ShopOrder> findAllByOrderByCreatedAtDesc(Pageable pageable);
}
