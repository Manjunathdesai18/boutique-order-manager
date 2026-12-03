package com.boutique.manager.controller;

import com.boutique.manager.dto.DashboardSummary;
import com.boutique.manager.dto.MonthlySummaryDto;
import com.boutique.manager.service.OrderService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private final OrderService orderService;

    public DashboardController(OrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping("/summary")
    public DashboardSummary getSummary() {
        return orderService.getDashboardSummary();
    }

    @GetMapping("/monthly")
    public List<MonthlySummaryDto> getMonthlySummary(@RequestParam(defaultValue = "6") int months) {
        return orderService.getMonthlySummary(months);
    }
}
