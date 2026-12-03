package com.boutique.manager.repository;

import com.boutique.manager.model.OrderPhoto;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface OrderPhotoRepository extends JpaRepository<OrderPhoto, Long> {
    Optional<OrderPhoto> findByIdAndOrderId(Long id, Long orderId);
    java.util.List<OrderPhoto> findByOrderIdOrderByUploadedAtAsc(Long orderId);
}
