package com.inventory.dto;
import lombok.*;
import java.math.BigDecimal;

@Data @NoArgsConstructor @AllArgsConstructor @Builder
public class CategoryStatsDTO {
    private String category;
    private Long productCount;
    private BigDecimal totalInventoryValue;
    private BigDecimal revenueThisMonth;
    private BigDecimal revenueLastMonth;
    private Double monthOverMonthGrowth;
    private Long unitsSoldThisMonth;
}
