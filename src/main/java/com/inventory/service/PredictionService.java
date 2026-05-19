package com.inventory.service;

import com.inventory.dto.BulkPredictionRequestDTO;
import com.inventory.dto.PredictionRequestDTO;
import com.inventory.dto.ProductLowStockAlert;
import com.inventory.model.AIPrediction;
import com.inventory.model.Product;
import com.inventory.repository.AIPredictionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.CompletableFuture;

@Service
@RequiredArgsConstructor
@Slf4j
public class PredictionService {

    private final ProductService         productService;
    private final SaleService            saleService;
    private final ClaudeAIService        claudeAIService;
    private final AIPredictionRepository predictionRepository;

    public AIPrediction predictForProduct(PredictionRequestDTO req) {
        Product product = productService.getProduct(req.getProductId());
        List<Map<String, Object>> history = saleService.getMonthlySalesHistory(product.getId());
        log.info("Running AI prediction for product='{}', period={}", product.getName(), req.getPeriod());

        AIPrediction prediction = claudeAIService.predictSalesAndRevenue(
            product.getName(), product.getCategory(), product.getPrice(),
            product.getQuantity(), history, req.getPeriod());

        prediction.setProductId(product.getId());
        prediction.setHistoricalDataPoints(history.size());
        return predictionRepository.save(prediction);
    }

    @Async
    public CompletableFuture<List<AIPrediction>> predictBulk(BulkPredictionRequestDTO req) {
        List<Product> products;
        if (req.getProductIds() != null && !req.getProductIds().isEmpty()) {
            products = req.getProductIds().stream().map(productService::getProduct).toList();
        } else if (req.getCategory() != null) {
            products = productService.getProductsByCategory(req.getCategory());
        } else {
            products = productService.getAllProducts(null, null, PageRequest.of(0, 200)).getContent();
        }

        List<AIPrediction> results = new ArrayList<>();
        for (Product p : products) {
            try {
                List<Map<String, Object>> history = saleService.getMonthlySalesHistory(p.getId());
                AIPrediction pred = claudeAIService.predictSalesAndRevenue(
                    p.getName(), p.getCategory(), p.getPrice(),
                    p.getQuantity(), history, req.getPeriod());
                pred.setProductId(p.getId());
                pred.setHistoricalDataPoints(history.size());
                results.add(predictionRepository.save(pred));
            } catch (Exception e) {
                log.error("Bulk prediction failed for product id={}: {}", p.getId(), e.getMessage());
            }
        }
        log.info("Bulk prediction complete: {} products predicted", results.size());
        return CompletableFuture.completedFuture(results);
    }

    public List<AIPrediction> getPredictionHistory(Long productId, int limit) {
        return predictionRepository.findByProductIdOrderByCreatedAtDesc(productId, PageRequest.of(0, limit));
    }

    public Optional<AIPrediction> getLatestPrediction(Long productId, AIPrediction.PredictionPeriod period) {
        return predictionRepository.findFirstByProductIdAndPeriodOrderByCreatedAtDesc(productId, period);
    }

    public List<AIPrediction> getLatestPredictionsByPeriod(AIPrediction.PredictionPeriod period, int limit) {
        return predictionRepository.findByPeriodOrderByCreatedAtDesc(period, PageRequest.of(0, limit));
    }

    public List<ProductLowStockAlert> generateLowStockAlerts() {
        List<Product> lowStock = productService.getLowStockProducts();
        List<ProductLowStockAlert> alerts = new ArrayList<>();
        for (Product p : lowStock) {
            String urgency = p.getQuantity() == 0 ? "CRITICAL"
                : p.getQuantity() <= p.getReorderLevel() / 2 ? "HIGH" : "MEDIUM";
            int suggested = p.getReorderQuantity() != null
                ? p.getReorderQuantity() : p.getReorderLevel() * 3;
            alerts.add(ProductLowStockAlert.builder()
                .productId(p.getId()).name(p.getName()).sku(p.getSku())
                .category(p.getCategory()).currentQuantity(p.getQuantity())
                .reorderLevel(p.getReorderLevel()).suggestedReorderQty(suggested)
                .supplierEmail(p.getSupplierEmail()).urgency(urgency).build());
        }
        alerts.sort(Comparator.comparingInt(a -> urgencyRank(a.getUrgency())));
        return alerts;
    }

    private int urgencyRank(String u) {
        return switch (u) { case "CRITICAL" -> 0; case "HIGH" -> 1; default -> 2; };
    }

    @Scheduled(cron = "0 0 2 * * *")
    public void scheduledNightlyPredictions() {
        log.info("Starting scheduled nightly AI predictions...");
        // BulkPredictionRequestDTO uses @Data — construct with setter, not builder
        BulkPredictionRequestDTO req = new BulkPredictionRequestDTO();
        req.setPeriod(AIPrediction.PredictionPeriod.NEXT_30_DAYS);
        predictBulk(req);
    }
}
