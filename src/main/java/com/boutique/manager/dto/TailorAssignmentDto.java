package com.boutique.manager.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * One assigned line-item for a tailor, with measurement snapshot and
 * reference photos. No billing info is exposed.
 */
public record TailorAssignmentDto(
        Long itemId,
        Long orderId,
        String orderNumber,
        String garmentType,
        Integer quantity,
        String status,
        String fabricDetails,
        String designNotes,
        Double tailorWage,
        double wageTotal,
        LocalDate orderDate,
        LocalDate trialDate,
        LocalDate deliveryDate,
        boolean overdue,
        LocalDateTime completedAt,
        MeasurementDto measurementSnapshot,
        List<TailorPhotoDto> photos,
        String customerName
) {
    public record TailorPhotoDto(Long photoId, String url, String caption, String fileName) {}
}
