package com.inventory.dto;
import com.inventory.model.AIPrediction;
import jakarta.validation.constraints.*;
import lombok.Data;
import java.util.List;

@Data
public class BulkPredictionRequestDTO {
    @NotNull private AIPrediction.PredictionPeriod period;
    private List<Long> productIds;
    private String category;
}
