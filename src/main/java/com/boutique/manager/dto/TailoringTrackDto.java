package com.boutique.manager.dto;

import java.time.LocalDate;
import java.util.List;

/** Public read-only tailoring status; sensitive address/notes/payments masked. */
public record TailoringTrackDto(
        String orderNumber,
        String customerName,
        String status,
        LocalDate orderDate,
        LocalDate trialDate,
        LocalDate deliveryDate,
        boolean overdue,
        List<TrackItem> items
) {
    public record TrackItem(
            Long itemId,
            String garmentType,
            Integer quantity,
            String status
    ) {}
}
