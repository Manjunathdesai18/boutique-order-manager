package com.boutique.manager.repository;

import com.boutique.manager.model.OrderItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {
    Optional<OrderItem> findByIdAndOrderId(Long id, Long orderId);
    List<OrderItem> findByTailorId(Long tailorId);
}
