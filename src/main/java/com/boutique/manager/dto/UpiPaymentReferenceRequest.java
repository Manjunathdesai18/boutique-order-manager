package com.boutique.manager.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpiPaymentReferenceRequest(
        @NotBlank(message = "Phone number is required")
        String customerPhone,
        @NotBlank(message = "UPI reference / UTR number is required")
        @Size(min = 6, max = 40, message = "Enter the UPI reference / UTR number from your payment app")
        String reference
) {}
