package com.boutique.manager.dto;

import com.boutique.manager.model.MovementType;
import java.time.LocalDateTime;

public record StockMovementDto(
        Long id,
        Double changeQuantity,
        MovementType movementType,
        String reason,
        LocalDateTime createdAt
) {}
