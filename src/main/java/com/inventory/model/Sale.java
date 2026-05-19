package com.inventory.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "sales", indexes = {
    @Index(name = "idx_sale_product", columnList = "product_id"),
    @Index(name = "idx_sale_date", columnList = "sale_date"),
    @Index(name = "idx_sale_channel", columnList = "channel")
})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Sale {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id", nullable = false)
    @JsonIgnore
    private Product product;

    @Column(name = "product_id", insertable = false, updatable = false)
    private Long productId;

    @NotNull(message = "Quantity sold is required")
    @Min(value = 1, message = "Quantity must be at least 1")
    @Column(name = "quantity_sold", nullable = false)
    private Integer quantitySold;

    @NotNull(message = "Unit price is required")
    @DecimalMin(value = "0.01")
    @Column(name = "unit_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal unitPrice;

    @Column(name = "total_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalAmount;

    @Column(name = "discount_percent", precision = 5, scale = 2)
    @DecimalMin("0.00") @DecimalMax("100.00")
    @Builder.Default
    private BigDecimal discountPercent = BigDecimal.ZERO;

    @Column(name = "cost_price", precision = 12, scale = 2)
    private BigDecimal costPrice;

    @Column(name = "profit", precision = 12, scale = 2)
    private BigDecimal profit;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private SaleChannel channel = SaleChannel.IN_STORE;

    @Column(name = "customer_name")
    private String customerName;

    @Column(name = "customer_email")
    private String customerEmail;

    @Column(name = "invoice_number", unique = true)
    private String invoiceNumber;

    @Column(name = "notes")
    private String notes;

    @Column(name = "sale_date", nullable = false)
    private LocalDateTime saleDate;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    @PreUpdate
    private void computeFields() {
        if (unitPrice != null && quantitySold != null) {
            BigDecimal gross = unitPrice.multiply(BigDecimal.valueOf(quantitySold));
            if (discountPercent != null && discountPercent.compareTo(BigDecimal.ZERO) > 0) {
                BigDecimal discountFactor = BigDecimal.ONE.subtract(
                    discountPercent.divide(BigDecimal.valueOf(100), 4, java.math.RoundingMode.HALF_UP));
                totalAmount = gross.multiply(discountFactor).setScale(2, java.math.RoundingMode.HALF_UP);
            } else {
                totalAmount = gross.setScale(2, java.math.RoundingMode.HALF_UP);
            }
        }
        if (totalAmount != null && costPrice != null && quantitySold != null) {
            profit = totalAmount.subtract(costPrice.multiply(BigDecimal.valueOf(quantitySold)))
                                .setScale(2, java.math.RoundingMode.HALF_UP);
        }
        if (saleDate == null) {
            saleDate = LocalDateTime.now();
        }
    }

    public enum SaleChannel {
        IN_STORE, ONLINE, WHOLESALE, MOBILE_APP, THIRD_PARTY
    }
}
