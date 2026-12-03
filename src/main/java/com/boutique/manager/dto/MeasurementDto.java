package com.boutique.manager.dto;

import java.time.LocalDateTime;

public record MeasurementDto(
        Double bust,
        Double waist,
        Double hip,
        Double shoulder,
        Double sleeveLength,
        Double armhole,
        Double blouseLength,
        Double kurtiLength,
        Double frontNeckDepth,
        Double backNeckDepth,
        Double apexPoint,
        Double blouseWaist,
        Double waistToKnee,
        Double salwarLength,
        Double palazzoLength,
        Double bottomRound,
        Double lehengaLength,
        String notes,
        LocalDateTime updatedAt
) {
    public MeasurementDto(Double bust, Double waist, Double hip, Double shoulder,
                          Double sleeveLength, Double armhole, Double blouseLength,
                          Double kurtiLength, String notes, LocalDateTime updatedAt) {
        this(bust, waist, hip, shoulder, sleeveLength, armhole, blouseLength, kurtiLength,
                null, null, null, null, null, null, null, null, null, notes, updatedAt);
    }
}
