package com.boutique.manager.dto;

import java.time.LocalDate;

/**
 * Editable order-slip header fields. Line items have their own endpoints so
 * that individual garment statuses and tailor assignments stay independent.
 */
public record OrderUpdateRequest(
        LocalDate trialDate,
        LocalDate deliveryDate,
        String fabricDetails,
        String designNotes
) {}
