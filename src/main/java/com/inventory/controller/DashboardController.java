package com.inventory.controller;

import com.inventory.dto.*;
import com.inventory.service.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/dashboard")
@RequiredArgsConstructor
@Tag(name = "Dashboard", description = "Aggregated KPIs and business overview")
public class DashboardController {

    private final ProductService productService;
    private final SaleService saleService;
    private final PredictionService predictionService;
    private final ClaudeAIService claudeAIService;

    @GetMapping("/summary")
    @Operation(
        summary = "Get full dashboard summary",
        description = "Returns all key business metrics: inventory KPIs, sales KPIs, " +
                      "top sellers, low stock alerts, and an AI-generated insight."
    )
    public ResponseEntity<ApiResponse<DashboardSummaryDTO>> getDashboardSummary() {

        var topSellers = saleService.getTopSellers(5,
            LocalDateTime.now().minusDays(30), LocalDateTime.now());
        var lowStockAlerts = predictionService.generateLowStockAlerts();

        // Build metric map for AI insight
        Map<String, Object> metrics = Map.of(
            "lowStockItems", productService.countLowStockProducts(),
            "outOfStockItems", productService.countOutOfStockProducts(),
            "revenueThisMonth", saleService.getRevenueThisMonth(),
            "profitMargin", saleService.getProfitMarginThisMonth(),
            "salesCountToday", saleService.getSalesCountToday(),
            "topProductThisMonth", topSellers.isEmpty() ? "N/A" : topSellers.get(0).getProductName()
        );

        String aiInsight = claudeAIService.generateDashboardInsight(metrics);

        var summary = DashboardSummaryDTO.builder()
            .totalProducts(productService.getAllProducts(null, null,
                org.springframework.data.domain.PageRequest.of(0, 1)).getTotalElements())
            .activeProducts(productService.countActiveProducts())
            .lowStockProducts(productService.countLowStockProducts())
            .outOfStockProducts(productService.countOutOfStockProducts())
            .totalInventoryValue(productService.getTotalInventoryValue())
            .revenueToday(saleService.getRevenueToday())
            .revenueThisMonth(saleService.getRevenueThisMonth())
            .revenueThisYear(saleService.getRevenueThisYear())
            .totalSalesToday(saleService.getSalesCountToday())
            .totalSalesThisMonth(saleService.getSalesCountThisMonth())
            .profitThisMonth(saleService.getProfitThisMonth())
            .profitMarginThisMonth(saleService.getProfitMarginThisMonth())
            .topSellingProducts(topSellers)
            .lowStockAlerts(lowStockAlerts)
            .aiInsight(aiInsight)
            .generatedAt(LocalDateTime.now())
            .build();

        return ResponseEntity.ok(ApiResponse.ok(summary));
    }

    @GetMapping("/health")
    @Operation(summary = "API health check")
    public ResponseEntity<ApiResponse<Map<String, Object>>> health() {
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
            "status", "UP",
            "service", "Inventory Management API",
            "version", "1.0.0",
            "timestamp", LocalDateTime.now(),
            "ai", "Claude claude-sonnet-4-20250514"
        )));
    }
}
