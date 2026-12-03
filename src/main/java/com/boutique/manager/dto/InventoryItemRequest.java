package com.boutique.manager.dto;

import com.boutique.manager.model.InventoryCategory;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record InventoryItemRequest(
        @NotBlank(message = "SKU is required")
        String sku,
        @NotBlank(message = "Item name is required")
        String name,
        @NotNull(message = "Category is required")
        InventoryCategory category,
        @NotBlank(message = "Unit is required")
        String unit,
        @DecimalMin(value = "0.0", message = "Stock quantity cannot be negative")
        Double quantityInStock,
        @DecimalMin(value = "0.0", message = "Reorder level cannot be negative")
        Double reorderLevel,
        @DecimalMin(value = "0.0", message = "Unit cost cannot be negative")
        Double unitCost,
        @DecimalMin(value = "0.0", message = "Selling price cannot be negative")
        Double sellingPrice,
        String supplierName
) {}
