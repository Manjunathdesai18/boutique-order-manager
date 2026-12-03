package com.boutique.manager.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record ShopOrderItemRequest(
        @NotNull(message = "Product ID is required") Long productId,
        String selectedSize,
        @Min(value = 1, message = "Quantity must be at least 1") Integer quantity
) {}
