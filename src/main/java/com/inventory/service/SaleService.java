package com.inventory.service;

import com.inventory.dto.*;
import com.inventory.exception.ResourceNotFoundException;
import com.inventory.model.Product;
import com.inventory.model.Sale;
import com.inventory.repository.ProductRepository;
import com.inventory.repository.SaleRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class SaleService {

    private final SaleRepository saleRepository;
    private final ProductRepository productRepository;

    // ─── Record a Sale ────────────────────────────────────────────────────────

    @Transactional
    public Sale recordSale(SaleCreateRequest req) {
        Product product = productRepository.findById(req.getProductId())
            .orElseThrow(() -> new ResourceNotFoundException("Product", "id", req.getProductId()));

        if (product.getQuantity() < req.getQuantitySold()) {
            throw new IllegalArgumentException(
                "Insufficient stock. Available: " + product.getQuantity() +
                ", requested: " + req.getQuantitySold());
        }

        // Build sale
        Sale sale = Sale.builder()
            .product(product)
            .productId(product.getId())
            .quantitySold(req.getQuantitySold())
            .unitPrice(req.getUnitPrice())
            .discountPercent(req.getDiscountPercent() != null ? req.getDiscountPercent() : BigDecimal.ZERO)
            .costPrice(product.getCostPrice())
            .channel(req.getChannel() != null ? req.getChannel() : Sale.SaleChannel.IN_STORE)
            .customerName(req.getCustomerName())
            .customerEmail(req.getCustomerEmail())
            .notes(req.getNotes())
            .saleDate(req.getSaleDate() != null ? req.getSaleDate() : LocalDateTime.now())
            .invoiceNumber(generateInvoiceNumber())
            .build();

        Sale saved = saleRepository.save(sale);

        // Deduct stock
        int updated = productRepository.deductStock(product.getId(), req.getQuantitySold());
        if (updated == 0) throw new IllegalStateException("Stock deduction failed");

        // Update product status if out of stock
        product = productRepository.findById(product.getId()).get();
        if (product.getQuantity() == 0) {
            product.setStatus(Product.ProductStatus.OUT_OF_STOCK);
            productRepository.save(product);
        }

        log.info("Recorded sale: invoiceNo={}, product={}, qty={}, total={}",
            saved.getInvoiceNumber(), product.getName(),
            req.getQuantitySold(), saved.getTotalAmount());
        return saved;
    }

    // ─── Query Sales ──────────────────────────────────────────────────────────

    public Sale getSale(Long id) {
        return saleRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Sale", "id", id));
    }

    public Page<Sale> getSalesByProduct(Long productId, Pageable pageable) {
        return saleRepository.findByProductId(productId, pageable);
    }

    public List<Sale> getSalesBetween(LocalDateTime from, LocalDateTime to) {
        return saleRepository.findSalesBetween(from, to);
    }

    // ─── Revenue KPIs ─────────────────────────────────────────────────────────

    public BigDecimal getRevenueToday() {
        LocalDateTime startOfDay = LocalDateTime.now().toLocalDate().atStartOfDay();
        return saleRepository.sumRevenueBetween(startOfDay, LocalDateTime.now());
    }

    public BigDecimal getRevenueThisMonth() {
        LocalDateTime start = LocalDateTime.now().withDayOfMonth(1).toLocalDate().atStartOfDay();
        return saleRepository.sumRevenueBetween(start, LocalDateTime.now());
    }

    public BigDecimal getRevenueThisYear() {
        LocalDateTime start = LocalDateTime.now().withDayOfYear(1).toLocalDate().atStartOfDay();
        return saleRepository.sumRevenueBetween(start, LocalDateTime.now());
    }

    public BigDecimal getProfitThisMonth() {
        LocalDateTime start = LocalDateTime.now().withDayOfMonth(1).toLocalDate().atStartOfDay();
        return saleRepository.sumProfitBetween(start, LocalDateTime.now());
    }

    public Long getSalesCountToday() {
        LocalDateTime startOfDay = LocalDateTime.now().toLocalDate().atStartOfDay();
        return saleRepository.countSalesBetween(startOfDay, LocalDateTime.now());
    }

    public Long getSalesCountThisMonth() {
        LocalDateTime start = LocalDateTime.now().withDayOfMonth(1).toLocalDate().atStartOfDay();
        return saleRepository.countSalesBetween(start, LocalDateTime.now());
    }

    // ─── Top Sellers ──────────────────────────────────────────────────────────

    public List<SaleSummaryDTO> getTopSellers(int limit, LocalDateTime from, LocalDateTime to) {
        List<Object[]> rows = saleRepository.findTopSellersBetween(
            from, to, PageRequest.of(0, limit));

        return rows.stream().map(r -> {
            BigDecimal revenue = toBigDecimal(r[5]);
            BigDecimal profit = toBigDecimal(r[6]);
            BigDecimal margin = BigDecimal.ZERO;
            if (revenue != null && revenue.compareTo(BigDecimal.ZERO) > 0 && profit != null) {
                margin = profit.divide(revenue, 4, RoundingMode.HALF_UP)
                               .multiply(BigDecimal.valueOf(100));
            }
            return SaleSummaryDTO.builder()
                .productId(((Number) r[0]).longValue())
                .productName((String) r[1])
                .category((String) r[2])
                .totalOrders(((Number) r[3]).longValue())
                .totalUnitsSold(((Number) r[4]).longValue())
                .totalRevenue(revenue)
                .totalProfit(profit)
                .avgOrderValue(toBigDecimal(r[7]))
                .profitMargin(margin.setScale(2, RoundingMode.HALF_UP))
                .build();
        }).toList();
    }

    // ─── Monthly Sales History (for AI) ──────────────────────────────────────

    public List<Map<String, Object>> getMonthlySalesHistory(Long productId) {
        List<Object[]> rows = saleRepository.findMonthlySalesForProduct(productId);
        List<Map<String, Object>> result = new ArrayList<>();

        for (Object[] r : rows) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("year", r[0]);
            m.put("month", r[1]);
            m.put("revenue", r[2]);
            m.put("unitsSold", r[3]);
            m.put("orders", r[4]);
            result.add(m);
        }
        return result;
    }

    // ─── Revenue by Channel ───────────────────────────────────────────────────

    public Map<String, Object> getRevenueByChannel(LocalDateTime from, LocalDateTime to) {
        List<Object[]> rows = saleRepository.findRevenueByChannel(from, to);
        Map<String, Object> result = new LinkedHashMap<>();
        for (Object[] r : rows) {
            result.put(r[0].toString(), Map.of(
                "count", r[1],
                "revenue", r[2]
            ));
        }
        return result;
    }

    // ─── Category Revenue ─────────────────────────────────────────────────────

    public List<CategoryStatsDTO> getCategoryStats(LocalDateTime from, LocalDateTime to) {
        List<Object[]> rows = saleRepository.findRevenueByCategoryBetween(from, to);
        return rows.stream().map(r -> CategoryStatsDTO.builder()
            .category((String) r[0])
            .revenueThisMonth(toBigDecimal(r[3]))
            .unitsSoldThisMonth(((Number) r[2]).longValue())
            .build()).toList();
    }

    // ─── Profit Margin ───────────────────────────────────────────────────────

    public BigDecimal getProfitMarginThisMonth() {
        BigDecimal revenue = getRevenueThisMonth();
        BigDecimal profit = getProfitThisMonth();
        if (revenue == null || revenue.compareTo(BigDecimal.ZERO) == 0) return BigDecimal.ZERO;
        if (profit == null) return BigDecimal.ZERO;
        return profit.divide(revenue, 4, RoundingMode.HALF_UP)
                     .multiply(BigDecimal.valueOf(100))
                     .setScale(2, RoundingMode.HALF_UP);
    }

    // ─── Invoice Number ───────────────────────────────────────────────────────

    private String generateInvoiceNumber() {
        return "INV-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd")) +
               "-" + String.format("%06d", (long)(Math.random() * 1_000_000));
    }

    private BigDecimal toBigDecimal(Object value) {
        if (value == null) return BigDecimal.ZERO;
        if (value instanceof BigDecimal bd) return bd;
        if (value instanceof Number number) {
            return BigDecimal.valueOf(number.doubleValue());
        }
        return new BigDecimal(value.toString());
    }
}
