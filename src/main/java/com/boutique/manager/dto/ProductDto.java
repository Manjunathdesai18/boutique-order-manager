package com.boutique.manager.dto;

import java.time.LocalDateTime;
import java.util.List;

public record ProductDto(
        Long id,
        String sku,
        String name,
        String slug,
        Long categoryId,
        String categoryName,
        String categorySlug,
        String description,
        String fabricDetails,
        String tags,
        Double mrp,
        Double sellingPrice,
        Integer stockQuantity,
        boolean soldOut,
        boolean lowStock,
        List<String> availableSizes,
        boolean featured,
        boolean active,
        String primaryImageUrl,
        List<ProductImageDto> images,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static ProductDto summary(Long id, String sku, String name, String slug, Long categoryId,
                                     String categoryName, String categorySlug, String description,
                                     String fabricDetails, String tags, Double mrp, Double sellingPrice,
                                     Integer stockQuantity, List<String> availableSizes, boolean featured,
                                     boolean active, String primaryImageUrl, LocalDateTime createdAt,
                                     LocalDateTime updatedAt) {
        int stock = stockQuantity == null ? 0 : stockQuantity;
        return new ProductDto(id, sku, name, slug, categoryId, categoryName, categorySlug, description,
                fabricDetails, tags, mrp, sellingPrice, stock, stock <= 0, stock > 0 && stock <= 3,
                availableSizes, featured, active, primaryImageUrl, List.of(), createdAt, updatedAt);
    }
}
