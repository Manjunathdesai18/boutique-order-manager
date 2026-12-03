package com.boutique.manager.dto;

import jakarta.validation.constraints.NotBlank;

public record RazorpayVerifyRequest(
        @NotBlank(message = "Order number is required")
        String orderNumber,
        @NotBlank(message = "Phone number is required")
        String customerPhone,
        @NotBlank(message = "Razorpay order id is required")
        String razorpayOrderId,
        @NotBlank(message = "Razorpay payment id is required")
        String razorpayPaymentId,
        @NotBlank(message = "Razorpay signature is required")
        String razorpaySignature
) {}
