package com.boutique.manager.dto;

public record ShopOrderItemDto(
        Long id,
        Long productId,
        String productName,
        String selectedSize,
        Double unitPrice,
        Integer quantity,
        Double lineTotal
) {}
