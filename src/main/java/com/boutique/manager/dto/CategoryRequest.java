package com.boutique.manager.dto;

import jakarta.validation.constraints.NotBlank;

public record CategoryRequest(
        @NotBlank(message = "Category name is required") String name,
        String slug,
        String imageUrl,
        Integer displayOrder,
        Boolean active
) {}
