package com.boutique.manager.dto;

import jakarta.validation.constraints.NotBlank;

public record ProductRequest(
        String sku,
        @NotBlank(message = "Product name is required") String name,
        String slug,
        Long categoryId,
        String description,
        String fabricDetails,
        String tags,
        Double mrp,
        Double sellingPrice,
        Integer stockQuantity,
        String availableSizes,
        Boolean featured,
        Boolean active
) {}
