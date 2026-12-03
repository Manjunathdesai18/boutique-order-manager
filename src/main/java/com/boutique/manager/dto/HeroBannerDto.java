package com.boutique.manager.dto;

public record HeroBannerDto(
        Long id,
        String titleCaption,
        String mediaType,
        String mediaUrl,
        String linkCategorySlug,
        boolean active,
        Integer displayOrder
) {}
