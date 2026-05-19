package com.inventory.dto;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data @NoArgsConstructor @AllArgsConstructor @Builder
public class DashboardSummaryDTO {
    private Long totalProducts;
    private Long activeProducts;
    private Long lowStockProducts;
    private Long outOfStockProducts;
    private BigDecimal totalInventoryValue;
    private BigDecimal revenueToday;
    private BigDecimal revenueThisMonth;
    private BigDecimal revenueThisYear;
    private Long totalSalesToday;
    private Long totalSalesThisMonth;
    private BigDecimal profitThisMonth;
    private BigDecimal profitMarginThisMonth;
    private List<SaleSummaryDTO> topSellingProducts;
    private List<ProductLowStockAlert> lowStockAlerts;
    private String aiInsight;
    private LocalDateTime generatedAt;
}
