package com.inventory.dto;
import jakarta.validation.constraints.*;
import lombok.*;
import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProductCreateRequest {
    @NotBlank(message = "Name is required")   private String name;
    @NotBlank @Pattern(regexp = "^[A-Z0-9\\-]{4,20}$", message = "Invalid SKU") private String sku;
    private String description;
    @NotBlank private String category;
    @NotNull @DecimalMin("0.01")  private BigDecimal price;
    @NotNull @DecimalMin("0.00")  private BigDecimal costPrice;
    @NotNull @Min(0)              private Integer quantity;
    @NotNull @Min(0)              private Integer reorderLevel;
    private Integer reorderQuantity;
    private String supplierName;
    private String supplierEmail;
    private String imageUrl;
    private String barcode;
    private Double weightKg;
    private String location;
}
