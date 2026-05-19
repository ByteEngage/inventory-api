package com.inventory.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "predictions", indexes = {
    @Index(name = "idx_prediction_product", columnList = "product_id"),
    @Index(name = "idx_prediction_created", columnList = "created_at")
})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class AIPrediction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "product_id")
    private Long productId;

    @Column(name = "product_name")
    private String productName;

    @Column(name = "category")
    private String category;

    @Enumerated(EnumType.STRING)
    @Column(name = "prediction_period", nullable = false)
    private PredictionPeriod period;

    @Column(name = "predicted_units_sold")
    private Integer predictedUnitsSold;

    @Column(name = "predicted_revenue", precision = 12, scale = 2)
    private BigDecimal predictedRevenue;

    @Column(name = "predicted_profit", precision = 12, scale = 2)
    private BigDecimal predictedProfit;

    @Column(name = "confidence_score", precision = 5, scale = 2)
    private BigDecimal confidenceScore;

    @Column(name = "trend")
    @Enumerated(EnumType.STRING)
    private Trend trend;

    @Column(name = "growth_rate_percent", precision = 6, scale = 2)
    private BigDecimal growthRatePercent;

    @Column(name = "recommended_restock_qty")
    private Integer recommendedRestockQty;

    @Column(name = "risk_level")
    @Enumerated(EnumType.STRING)
    private RiskLevel riskLevel;

    @Column(name = "ai_rationale", length = 2000)
    private String aiRationale;

    @Column(name = "ai_model")
    @Builder.Default
    private String aiModel = "claude-sonnet-4-20250514";

    @Column(name = "historical_data_points")
    private Integer historicalDataPoints;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    public enum PredictionPeriod {
        NEXT_7_DAYS("Next 7 Days"),
        NEXT_30_DAYS("Next 30 Days"),
        NEXT_90_DAYS("Next 90 Days"),
        NEXT_6_MONTHS("Next 6 Months"),
        NEXT_YEAR("Next Year");

        private final String label;
        PredictionPeriod(String label) { this.label = label; }
        public String getLabel() { return label; }
    }

    public enum Trend {
        STRONG_GROWTH, MODERATE_GROWTH, STABLE, MODERATE_DECLINE, STRONG_DECLINE
    }

    public enum RiskLevel {
        LOW, MEDIUM, HIGH, CRITICAL
    }
}
