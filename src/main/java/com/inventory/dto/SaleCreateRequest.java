package com.inventory.dto;
import com.inventory.model.Sale;
import jakarta.validation.constraints.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SaleCreateRequest {
    @NotNull private Long productId;
    @NotNull @Min(1) private Integer quantitySold;
    @NotNull @DecimalMin("0.01") private BigDecimal unitPrice;
    @DecimalMin("0.00") @DecimalMax("100.00") private BigDecimal discountPercent;
    private Sale.SaleChannel channel;
    private String customerName;
    private String customerEmail;
    private String notes;
    private LocalDateTime saleDate;
}
