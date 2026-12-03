package com.boutique.manager.dto;

import com.boutique.manager.model.OrderStatus;
import java.time.LocalDate;
import java.util.List;

public record OrderResponse(
        Long id,
        String orderNumber,
        Long customerId,
        String customerName,
        String customerPhone,
        String garmentType,
        String fabricDetails,
        String designNotes,
        Double subtotalAmount,
        Double gstPercent,
        Double gstAmount,
        Double totalPrice,
        Double advancePaid,
        Double balanceAmount,
        LocalDate orderDate,
        LocalDate trialDate,
        LocalDate deliveryDate,
        OrderStatus status,
        boolean overdue,
        List<OrderItemResponse> items,
        List<PaymentTransactionDto> payments,
        List<OrderPhotoDto> photos,
        MeasurementDto measurementSnapshot,
        String upiQrDataUri
) {}
