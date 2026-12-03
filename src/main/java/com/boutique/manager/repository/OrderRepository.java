package com.boutique.manager.repository;

import com.boutique.manager.model.Order;
import com.boutique.manager.model.OrderStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;

public interface OrderRepository extends JpaRepository<Order, Long>, JpaSpecificationExecutor<Order> {

    List<Order> findAllByOrderByDeliveryDateAsc();

    java.util.Optional<Order> findByOrderNumber(String orderNumber);

    List<Order> findByCustomerIdOrderByOrderDateDesc(Long customerId);

    org.springframework.data.domain.Page<Order> findByCustomerId(Long customerId, org.springframework.data.domain.Pageable pageable);

    boolean existsByCustomerIdAndStatusNot(Long customerId, OrderStatus status);
}
