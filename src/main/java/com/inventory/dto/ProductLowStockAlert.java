package com.inventory.dto;
import lombok.*;

@Data @NoArgsConstructor @AllArgsConstructor @Builder
public class ProductLowStockAlert {
    private Long productId;
    private String name;
    private String sku;
    private String category;
    private Integer currentQuantity;
    private Integer reorderLevel;
    private Integer suggestedReorderQty;
    private String supplierEmail;
    private String urgency;
}
