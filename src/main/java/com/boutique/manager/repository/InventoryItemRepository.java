package com.boutique.manager.repository;

import com.boutique.manager.model.InventoryCategory;
import com.boutique.manager.model.InventoryItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InventoryItemRepository extends JpaRepository<InventoryItem, Long> {
    boolean existsBySkuIgnoreCase(String sku);
    List<InventoryItem> findAllByOrderByNameAsc();
    List<InventoryItem> findByCategoryOrderByNameAsc(InventoryCategory category);
}
