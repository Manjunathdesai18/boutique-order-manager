package com.boutique.manager.dto;

import java.time.LocalDateTime;
import java.util.List;

public record ShopOrderDto(
        Long id,
        String orderNumber,
        Long customerId,
        String customerName,
        String customerPhone,
        String customerEmail,
        String shippingAddress,
        String deliveryType,
        String paymentMode,
        String paymentStatus,
        String orderStatus,
        Double subtotalAmount,
        Double gstPercent,
        Double gstAmount,
        Double totalAmount,
        String notes,
        String paymentReference,
        String paymentGateway,
        LocalDateTime paymentSubmittedAt,
        LocalDateTime paidAt,
        LocalDateTime createdAt,
        List<ShopOrderItemDto> items,
        String upiQrDataUri
) {}
