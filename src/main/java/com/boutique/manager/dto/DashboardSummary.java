package com.boutique.manager.dto;

public record DashboardSummary(
        long activeOrders,
        long dueToday,
        long dueNext3Days,
        long overdueOrders,
        long readyForPickup,
        long trialDueNext3Days,
        double totalPendingBalance
) {}
