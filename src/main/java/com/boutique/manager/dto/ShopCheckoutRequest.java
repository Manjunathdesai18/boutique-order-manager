package com.boutique.manager.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record ShopCheckoutRequest(
        @NotBlank(message = "Customer name is required") String customerName,
        @NotBlank(message = "Phone number is required") String customerPhone,
        @Email(message = "Enter a valid email address")
        @Size(max = 150, message = "Email address is too long")
        String customerEmail,
        String shippingAddress,
        String deliveryType,   // PICKUP | DELIVERY
        String paymentMode,    // UPI | CARD | COD
        String notes,
        @NotEmpty(message = "Your bag is empty") @Valid List<ShopOrderItemRequest> items
) {}
