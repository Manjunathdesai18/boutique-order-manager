package com.boutique.manager.dto;

import com.boutique.manager.model.MovementType;
import jakarta.validation.constraints.NotNull;

public record StockAdjustmentRequest(
        @NotNull(message = "Quantity change is required")
        Double quantity,
        @NotNull(message = "Movement type is required")
        MovementType movementType,
        String reason
) {}
