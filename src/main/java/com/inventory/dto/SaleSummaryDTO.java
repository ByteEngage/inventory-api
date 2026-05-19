package com.inventory.dto;
import lombok.*;
import java.math.BigDecimal;

@Data @NoArgsConstructor @AllArgsConstructor @Builder
public class SaleSummaryDTO {
    private Long productId;
    private String productName;
    private String category;
    private Long totalOrders;
    private Long totalUnitsSold;
    private BigDecimal totalRevenue;
    private BigDecimal totalProfit;
    private BigDecimal avgOrderValue;
    private BigDecimal profitMargin;
}
