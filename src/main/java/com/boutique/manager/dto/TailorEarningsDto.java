package com.boutique.manager.dto;

public record TailorEarningsDto(
        Long tailorId,
        String tailorName,
        int dailyCapacity,
        double defaultPieceRate,
        long activeCount,
        long assignedToday,
        long dueTodayCount,
        long capacityUsedToday,
        long completedCount,
        // piece-rate wages
        double earnedToday,
        double earnedThisWeek,
        double earnedThisMonth,
        double totalEarned,
        double pendingWages
) {}
