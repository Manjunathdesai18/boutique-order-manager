package com.boutique.manager.dto;

import jakarta.validation.constraints.NotBlank;

public record RazorpayOrderRequest(
        @NotBlank(message = "Order number is required")
        String orderNumber,
        @NotBlank(message = "Phone number is required")
        String customerPhone
) {}
