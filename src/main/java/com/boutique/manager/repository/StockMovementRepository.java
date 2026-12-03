package com.boutique.manager.repository;

import com.boutique.manager.model.StockMovement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StockMovementRepository extends JpaRepository<StockMovement, Long> {
    List<StockMovement> findTop20ByInventoryItemIdOrderByCreatedAtDesc(Long inventoryItemId);
}
