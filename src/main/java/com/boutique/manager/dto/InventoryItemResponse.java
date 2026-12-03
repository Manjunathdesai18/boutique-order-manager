package com.boutique.manager.dto;

import com.boutique.manager.model.InventoryCategory;
import java.time.LocalDateTime;

public record InventoryItemResponse(
        Long id,
        String sku,
        String name,
        InventoryCategory category,
        String unit,
        Double quantityInStock,
        Double reorderLevel,
        Double unitCost,
        Double sellingPrice,
        String supplierName,
        boolean lowStock,
        LocalDateTime updatedAt
) {}
