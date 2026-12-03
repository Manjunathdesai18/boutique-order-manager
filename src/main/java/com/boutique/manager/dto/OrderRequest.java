package com.boutique.manager.dto;

import com.boutique.manager.model.PaymentMode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;

public record OrderRequest(
        @NotNull(message = "Customer ID is required")
        Long customerId,

        String garmentType,
        String fabricDetails,
        String designNotes,
        Double totalPrice,
        Double advancePaid,
        PaymentMode advancePaymentMode,
        String advanceReference,
        String advanceNote,
        LocalDate trialDate,

        @NotNull(message = "Delivery date is required")
        LocalDate deliveryDate,

        @Valid
        List<OrderItemRequest> items
) {
    public OrderRequest(Long customerId, String garmentType, String fabricDetails,
                        String designNotes, Double totalPrice, Double advancePaid,
                        LocalDate deliveryDate) {
        this(customerId, garmentType, fabricDetails, designNotes, totalPrice, advancePaid,
                PaymentMode.CASH, null, null, null, deliveryDate, null);
    }
}
