package com.boutique.manager.dto;

import com.boutique.manager.model.PaymentMode;
import java.time.LocalDateTime;

public record PaymentTransactionDto(
        Long id,
        Double amount,
        PaymentMode paymentMode,
        String referenceNumber,
        String note,
        LocalDateTime paidAt
) {}
