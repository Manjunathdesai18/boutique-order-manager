package com.boutique.manager.dto;

public record BannerRequest(
        String titleCaption,
        String mediaType,
        String mediaUrl,
        String linkCategorySlug,
        Boolean active,
        Integer displayOrder
) {}
