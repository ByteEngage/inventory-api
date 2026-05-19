package com.inventory.controller;

import com.inventory.dto.*;
import com.inventory.model.AIPrediction;
import com.inventory.service.ClaudeAIService;
import com.inventory.service.PredictionService;
import com.inventory.service.ProductService;
import com.inventory.service.SaleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/predictions")
@RequiredArgsConstructor
@Tag(name = "AI Predictions", description = "Claude AI-powered sales and revenue forecasting")
public class PredictionController {

    private final PredictionService predictionService;
    private final ClaudeAIService claudeAIService;
    private final SaleService saleService;
    private final ProductService productService;

    @PostMapping("/product")
    @Operation(
        summary = "Generate AI sales & revenue prediction for a single product",
        description = """
            Uses Claude AI (claude-sonnet-4-20250514) to analyze this product's historical
            monthly sales data and generate a prediction for the specified period.
            
            Returns: predicted units sold, predicted revenue, predicted profit,
            confidence score, trend direction, growth rate, recommended restock quantity,
            risk level, and the AI's rationale.
            """
    )
    public ResponseEntity<ApiResponse<AIPrediction>> predictForProduct(
            @Valid @RequestBody PredictionRequestDTO req) {
        AIPrediction prediction = predictionService.predictForProduct(req);
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.created("AI prediction generated", prediction));
    }

    @PostMapping("/bulk")
    @Operation(
        summary = "Generate AI predictions for multiple products (async)",
        description = "Triggers bulk AI predictions. Accepts a list of product IDs or a category filter. " +
                      "Runs asynchronously; results are stored and retrievable via history endpoints."
    )
    public ResponseEntity<ApiResponse<String>> predictBulk(
            @Valid @RequestBody BulkPredictionRequestDTO req) {
        predictionService.predictBulk(req);
        return ResponseEntity.accepted()
            .body(ApiResponse.ok("Bulk prediction started asynchronously. " +
                                 "Retrieve results via /predictions/period/{period}", null));
    }

    @GetMapping("/product/{productId}/history")
    @Operation(summary = "Get AI prediction history for a product")
    public ResponseEntity<ApiResponse<List<AIPrediction>>> getPredictionHistory(
            @PathVariable Long productId,
            @RequestParam(defaultValue = "10") int limit) {
        return ResponseEntity.ok(ApiResponse.ok(
            predictionService.getPredictionHistory(productId, limit)));
    }

    @GetMapping("/product/{productId}/latest")
    @Operation(summary = "Get the latest AI prediction for a product & period")
    public ResponseEntity<ApiResponse<AIPrediction>> getLatestPrediction(
            @PathVariable Long productId,
            @RequestParam AIPrediction.PredictionPeriod period) {
        return predictionService.getLatestPrediction(productId, period)
            .map(p -> ResponseEntity.ok(ApiResponse.ok(p)))
            .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/period/{period}")
    @Operation(summary = "Get all latest AI predictions for a given period")
    public ResponseEntity<ApiResponse<List<AIPrediction>>> getPredictionsByPeriod(
            @PathVariable AIPrediction.PredictionPeriod period,
            @RequestParam(defaultValue = "50") int limit) {
        return ResponseEntity.ok(ApiResponse.ok(
            predictionService.getLatestPredictionsByPeriod(period, limit)));
    }

    @GetMapping("/low-stock-alerts")
    @Operation(summary = "Get AI-enriched low stock alerts with reorder recommendations")
    public ResponseEntity<ApiResponse<List<ProductLowStockAlert>>> getLowStockAlerts() {
        return ResponseEntity.ok(ApiResponse.ok(predictionService.generateLowStockAlerts()));
    }

    @PostMapping("/chat")
    @Operation(
        summary = "Ask the AI a free-form inventory management question",
        description = "Send any question about your inventory, sales trends, pricing, or " +
                      "stock management to Claude. Optionally inject full inventory context."
    )
    public ResponseEntity<ApiResponse<AIChatResponse>> chat(
            @Valid @RequestBody AIChatRequest req) {

        String context = "";
        if (req.isIncludeInventoryContext()) {
            context = buildInventoryContext();
        }

        String answer = claudeAIService.answerInventoryQuestion(req.getQuestion(), context);
        AIChatResponse response = AIChatResponse.builder()
            .answer(answer)
            .model("claude-sonnet-4-20250514")
            .timestamp(LocalDateTime.now())
            .contextUsed(req.isIncludeInventoryContext() ? Map.of(
                "contextType", "full_inventory",
                "totalProducts", productService.countActiveProducts(),
                "revenueThisMonth", saleService.getRevenueThisMonth()
            ) : Map.of())
            .build();

        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    // ─── Helper ───────────────────────────────────────────────────────────────

    private String buildInventoryContext() {
        long totalProducts = productService.countActiveProducts();
        long lowStock = productService.countLowStockProducts();
        long outOfStock = productService.countOutOfStockProducts();
        var topSellers = saleService.getTopSellers(5,
            LocalDateTime.now().minusDays(30), LocalDateTime.now());

        StringBuilder sb = new StringBuilder();
        sb.append("Total Active Products: ").append(totalProducts).append("\n");
        sb.append("Low Stock Products: ").append(lowStock).append("\n");
        sb.append("Out of Stock: ").append(outOfStock).append("\n");
        sb.append("Total Inventory Value: $").append(productService.getTotalInventoryValue()).append("\n");
        sb.append("Revenue This Month: $").append(saleService.getRevenueThisMonth()).append("\n");
        sb.append("Profit This Month: $").append(saleService.getProfitThisMonth()).append("\n");
        sb.append("Top 5 Products (last 30 days):\n");
        topSellers.forEach(p ->
            sb.append("  - ").append(p.getProductName())
              .append(": $").append(p.getTotalRevenue())
              .append(" revenue, ").append(p.getTotalUnitsSold()).append(" units\n"));
        return sb.toString();
    }
}
