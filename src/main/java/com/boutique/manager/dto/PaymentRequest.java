package com.boutique.manager.dto;

import com.boutique.manager.model.PaymentMode;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

public record PaymentRequest(
        @NotNull(message = "Payment amount is required")
        @DecimalMin(value = "0.01", message = "Payment amount must be greater than zero")
        Double amount,
        PaymentMode paymentMode,
        String referenceNumber,
        String note
) {
    public PaymentRequest(Double amount) {
        this(amount, PaymentMode.CASH, null, null);
    }
}
