package com.boutique.manager.dto;

import java.time.LocalDateTime;
import java.util.List;

public record CustomerResponse(
        Long id,
        String name,
        String phone,
        String address,
        LocalDateTime createdAt,
        MeasurementDto measurement,
        List<OrderResponse> orders,
        List<MeasurementDto> measurementHistory
) {
    public CustomerResponse(Long id, String name, String phone, String address,
                            LocalDateTime createdAt, MeasurementDto measurement,
                            List<OrderResponse> orders) {
        this(id, name, phone, address, createdAt, measurement, orders, List.of());
    }
}
