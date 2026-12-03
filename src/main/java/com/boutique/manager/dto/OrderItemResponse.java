package com.boutique.manager.dto;

import com.boutique.manager.model.OrderStatus;

public record OrderItemResponse(
        Long id,
        String garmentType,
        Integer quantity,
        Double unitPrice,
        Double lineTotal,
        String fabricDetails,
        String designNotes,
        OrderStatus status,
        Long tailorId,
        String tailorName,
        Double tailorWage
) {}
