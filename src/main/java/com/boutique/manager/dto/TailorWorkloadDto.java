package com.boutique.manager.dto;

public record TailorWorkloadDto(
        Long id,
        String name,
        String phone,
        String specialty,
        Integer dailyCapacity,
        Double defaultPieceRate,
        boolean active,
        long activeItemsCount,
        long dueTodayItemsCount,
        long completedItemsCount,
        double earnedWages,
        double pendingWages
) {}
