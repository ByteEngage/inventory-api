package com.inventory.dto;
import com.inventory.model.AIPrediction;
import jakarta.validation.constraints.*;
import lombok.Data;

@Data
public class PredictionRequestDTO {
    @NotNull private Long productId;
    @NotNull private AIPrediction.PredictionPeriod period;
    private boolean includeSeasonalAnalysis;
    private boolean includeCategoryBenchmark;
}
