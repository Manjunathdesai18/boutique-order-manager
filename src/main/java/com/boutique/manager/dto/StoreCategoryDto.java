package com.boutique.manager.dto;

public record StoreCategoryDto(
        Long id,
        String name,
        String slug,
        String imageUrl,
        Integer displayOrder,
        boolean active
) {}
