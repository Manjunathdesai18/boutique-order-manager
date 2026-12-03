package com.boutique.manager.dto;

public record MonthlySummaryDto(
        String month,
        long orderCount,
        double totalBilled,
        double totalCollected,
        double pendingBalance
) {}
