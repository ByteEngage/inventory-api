package com.inventory.dto;
import jakarta.validation.constraints.*;
import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StockAdjustRequest {
    @NotBlank private String type;
    @NotNull @Min(0) private Integer quantity;
    private String reason;
}
