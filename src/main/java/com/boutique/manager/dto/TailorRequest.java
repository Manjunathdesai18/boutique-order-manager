package com.boutique.manager.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record TailorRequest(
        @NotBlank(message = "Tailor name is required")
        String name,
        String phone,
        String specialty,
        @NotNull(message = "Daily capacity is required")
        @Min(value = 1, message = "Daily capacity must be at least 1")
        Integer dailyCapacity,
        @DecimalMin(value = "0.0", message = "Piece rate cannot be negative")
        Double defaultPieceRate,
        Boolean active
) {}
