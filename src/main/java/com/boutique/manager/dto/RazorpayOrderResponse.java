package com.boutique.manager.dto;

public record RazorpayOrderResponse(
        String keyId,
        String gatewayOrderId,
        Long amountPaise,
        String currency,
        String orderNumber,
        String customerName,
        String customerPhone,
        String description
) {}
