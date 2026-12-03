package com.boutique.manager.dto;

public record ProductImageDto(
        Long id,
        String imageUrl,
        boolean primary,
        Integer sortOrder
) {}
