package com.inventory.dto;
import com.inventory.model.Product;
import jakarta.validation.constraints.*;
import lombok.*;
import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProductUpdateRequest {
    private String name;
    private String description;
    private String category;
    @DecimalMin("0.01") private BigDecimal price;
    @DecimalMin("0.00") private BigDecimal costPrice;
    private Integer reorderLevel;
    private Integer reorderQuantity;
    private String supplierName;
    private String supplierEmail;
    private String imageUrl;
    private String barcode;
    private Double weightKg;
    private String location;
    private Product.ProductStatus status;
}
