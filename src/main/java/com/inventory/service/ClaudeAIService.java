package com.inventory.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.inventory.model.AIPrediction;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Claude AI Service.
 *
 * Behaviour:
 *  - If ANTHROPIC_API_KEY is set and valid  → calls Claude API (real AI)
 *  - If key is missing / placeholder        → runs built-in statistical mock
 *
 * The mock produces realistic-looking predictions from historical averages so
 * the entire app works end-to-end without an Anthropic account.
 */
@Service
@Slf4j
public class ClaudeAIService {

    private static final String PLACEHOLDER = "your-api-key-here";

    @Value("${anthropic.api.key:your-api-key-here}")
    private String apiKey;

    @Value("${anthropic.api.url:https://api.anthropic.com/v1/messages}")
    private String apiUrl;

    @Value("${anthropic.model:claude-sonnet-4-20250514}")
    private String model;

    @Value("${anthropic.max-tokens:2000}")
    private int maxTokens;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient   httpClient   = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(30))
        .build();

    // ── Public API ─────────────────────────────────────────────────────────────

    public AIPrediction predictSalesAndRevenue(
            String productName, String category, BigDecimal currentPrice,
            int currentStock, List<Map<String, Object>> monthlySales,
            AIPrediction.PredictionPeriod period) {

        if (isApiKeyMissing()) {
            log.info("No API key — using statistical mock for '{}'", productName);
            return mockPrediction(productName, category, currentPrice, currentStock, monthlySales, period);
        }

        String systemPrompt = """
            You are an expert inventory and sales analyst AI. Analyze historical sales data
            and generate accurate forecasts in strict JSON format.

            Respond with ONLY a valid JSON object — no markdown, no preamble:
            {
              "predictedUnitsSold": <integer>,
              "predictedRevenue":   <number, 2 decimal places>,
              "predictedProfit":    <number, 2 decimal places>,
              "confidenceScore":    <number 0-100>,
              "trend":              <"STRONG_GROWTH"|"MODERATE_GROWTH"|"STABLE"|"MODERATE_DECLINE"|"STRONG_DECLINE">,
              "growthRatePercent":  <number, can be negative>,
              "recommendedRestockQty": <integer>,
              "riskLevel":          <"LOW"|"MEDIUM"|"HIGH"|"CRITICAL">,
              "rationale":          <string, max 300 chars>
            }
            """;

        try {
            String raw = callClaude(systemPrompt,
                buildPredictionPrompt(productName, category, currentPrice, currentStock, monthlySales, period));
            return parsePredictionResponse(raw, productName, category, period);
        } catch (Exception e) {
            log.error("Claude API call failed for '{}': {} — falling back to mock", productName, e.getMessage());
            return mockPrediction(productName, category, currentPrice, currentStock, monthlySales, period);
        }
    }

    public String answerInventoryQuestion(String question, String inventoryContext) {
        if (isApiKeyMissing()) {
            return mockChatAnswer(question);
        }

        String systemPrompt = """
            You are an expert inventory management consultant. Answer concisely and practically.
            If inventory data is provided, reference specific numbers. Plain text only, no markdown.
            """;
        String userMessage = inventoryContext.isBlank()
            ? question
            : "Current inventory data:\n" + inventoryContext + "\n\nQuestion: " + question;

        try {
            return callClaude(systemPrompt, userMessage);
        } catch (Exception e) {
            log.error("AI chat failed: {}", e.getMessage());
            return mockChatAnswer(question);
        }
    }

    public String generateDashboardInsight(Map<String, Object> metrics) {
        if (isApiKeyMissing()) {
            return mockDashboardInsight(metrics);
        }

        String systemPrompt = """
            You are an inventory analytics AI. Given business metrics, produce ONE concise
            insight sentence (max 150 chars) highlighting the most actionable observation.
            Return ONLY the sentence — no punctuation prefix, no label.
            """;
        try {
            return callClaude(systemPrompt,
                "Metrics:\n" + formatMetrics(metrics) + "\nOne actionable insight:");
        } catch (Exception e) {
            log.warn("Dashboard insight failed: {}", e.getMessage());
            return mockDashboardInsight(metrics);
        }
    }

    // ── Mock implementations (no API key needed) ───────────────────────────────

    private boolean isApiKeyMissing() {
        return apiKey == null
            || apiKey.isBlank()
            || apiKey.equals(PLACEHOLDER)
            || apiKey.startsWith("your-");
    }

    /**
     * Statistical mock — uses actual historical data to produce realistic numbers.
     * Adds a small random variation so results don't look completely mechanical.
     */
    private AIPrediction mockPrediction(String name, String category, BigDecimal price,
                                         int stock, List<Map<String, Object>> history,
                                         AIPrediction.PredictionPeriod period) {

        // ── compute average monthly units from history ──────────────────────
        double avgMonthlyUnits = history.stream()
            .mapToDouble(m -> toDouble(m.getOrDefault("unitsSold", 0)))
            .average().orElse(10.0);

        // ── growth trend from last 3 months vs first 3 months ──────────────
        double growthRate = 0;
        if (history.size() >= 6) {
            double recent = history.subList(history.size() - 3, history.size()).stream()
                .mapToDouble(m -> toDouble(m.getOrDefault("unitsSold", 0))).average().orElse(0);
            double older  = history.subList(0, 3).stream()
                .mapToDouble(m -> toDouble(m.getOrDefault("unitsSold", 0))).average().orElse(1);
            growthRate = older > 0 ? ((recent - older) / older) * 100 : 0;
        }

        // ── period multiplier ───────────────────────────────────────────────
        double multiplier = switch (period) {
            case NEXT_7_DAYS   -> 7.0 / 30.0;
            case NEXT_30_DAYS  -> 1.0;
            case NEXT_90_DAYS  -> 3.0;
            case NEXT_6_MONTHS -> 6.0;
            case NEXT_YEAR     -> 12.0;
        };

        // apply trend + small random noise (±8 %)
        double noise = 1.0 + (new Random().nextDouble() * 0.16 - 0.08);
        double growthFactor = 1 + (growthRate / 100.0);
        int predictedUnits  = (int) Math.max(1,
            Math.round(avgMonthlyUnits * multiplier * growthFactor * noise));

        BigDecimal revenue = price.multiply(BigDecimal.valueOf(predictedUnits));
        BigDecimal margin  = categoryMargin(category);
        BigDecimal profit  = revenue.multiply(margin).setScale(2, RoundingMode.HALF_UP);

        AIPrediction.Trend trend = growthRate > 15 ? AIPrediction.Trend.STRONG_GROWTH
            : growthRate >  5 ? AIPrediction.Trend.MODERATE_GROWTH
            : growthRate > -5 ? AIPrediction.Trend.STABLE
            : growthRate >-15 ? AIPrediction.Trend.MODERATE_DECLINE
            :                   AIPrediction.Trend.STRONG_DECLINE;

        AIPrediction.RiskLevel risk = stock == 0 ? AIPrediction.RiskLevel.CRITICAL
            : stock < predictedUnits * 0.5 ? AIPrediction.RiskLevel.HIGH
            : stock < predictedUnits       ? AIPrediction.RiskLevel.MEDIUM
            :                                AIPrediction.RiskLevel.LOW;

        double confidence = history.size() >= 6 ? 72.0 + (new Random().nextDouble() * 10)
            : history.size() >= 3 ? 55.0 + (new Random().nextDouble() * 10)
            : 35.0 + (new Random().nextDouble() * 10);

        String rationale = String.format(
            "Statistical forecast based on %d months of history. "
            + "Average monthly sales: %.0f units. "
            + "Trend: %.1f%% growth rate. "
            + "Recommended restock covers projected demand plus 20%% buffer. "
            + "[Mock mode — add ANTHROPIC_API_KEY for AI-powered analysis]",
            history.size(), avgMonthlyUnits, growthRate);

        return AIPrediction.builder()
            .productName(name)
            .category(category)
            .period(period)
            .predictedUnitsSold(predictedUnits)
            .predictedRevenue(revenue.setScale(2, RoundingMode.HALF_UP))
            .predictedProfit(profit)
            .confidenceScore(BigDecimal.valueOf(confidence).setScale(2, RoundingMode.HALF_UP))
            .trend(trend)
            .growthRatePercent(BigDecimal.valueOf(growthRate).setScale(2, RoundingMode.HALF_UP))
            .recommendedRestockQty((int)(predictedUnits * 1.2) + 5)
            .riskLevel(risk)
            .aiRationale(rationale)
            .aiModel("statistical-mock")
            .historicalDataPoints(history.size())
            .build();
    }

    /** Typical gross margin by category */
    private BigDecimal categoryMargin(String category) {
        return switch (category == null ? "" : category.toLowerCase()) {
            case "electronics" -> new BigDecimal("0.28");
            case "footwear"    -> new BigDecimal("0.42");
            case "apparel"     -> new BigDecimal("0.55");
            case "beauty"      -> new BigDecimal("0.62");
            case "appliances"  -> new BigDecimal("0.30");
            default            -> new BigDecimal("0.35");
        };
    }

    private String mockChatAnswer(String question) {
        String q = question.toLowerCase();
        if (q.contains("restock") || q.contains("stock") || q.contains("inventory")) {
            return "Based on your inventory data, I recommend reviewing products where current " +
                   "quantity is below the reorder level. Prioritise items marked CRITICAL or HIGH " +
                   "urgency in the Low Stock Alerts page. Set up automated reorder triggers at 1.5× " +
                   "your average weekly sales to avoid stockouts.\n\n" +
                   "[Running in mock mode — add ANTHROPIC_API_KEY to application.properties for real AI answers]";
        }
        if (q.contains("profit") || q.contains("margin") || q.contains("revenue")) {
            return "To improve profitability, focus on your top-selling categories with the highest " +
                   "margin (typically Beauty and Apparel). Review slow-moving SKUs and consider " +
                   "markdowns to free up working capital. Use the AI Forecast page to identify " +
                   "which products are trending upward.\n\n" +
                   "[Running in mock mode — add ANTHROPIC_API_KEY to application.properties for real AI answers]";
        }
        if (q.contains("trend") || q.contains("sales") || q.contains("forecast")) {
            return "Review your Sales page for category-level revenue trends. Products with " +
                   "consistent month-over-month growth deserve higher reorder quantities. " +
                   "Use the AI Forecast feature to get period-specific predictions per product.\n\n" +
                   "[Running in mock mode — add ANTHROPIC_API_KEY to application.properties for real AI answers]";
        }
        return "This is a smart inventory management system. You can track products, record sales, " +
               "get low-stock alerts, and generate sales forecasts. Navigate using the sidebar to " +
               "explore all features.\n\n" +
               "[Running in mock mode — add ANTHROPIC_API_KEY to application.properties for real Claude AI answers]";
    }

    private String mockDashboardInsight(Map<String, Object> metrics) {
        Object lowStock = metrics.getOrDefault("lowStockItems", 0);
        Object revenue  = metrics.getOrDefault("revenueThisMonth", 0);
        if (toDouble(lowStock) > 3) {
            return lowStock + " products are low on stock — review the Low Stock Alerts page and reorder today.";
        }
        if (toDouble(revenue) > 0) {
            return "Revenue is tracking well this month. Check AI Forecast to plan your next restock cycle.";
        }
        return "Add your ANTHROPIC_API_KEY to get live AI-powered insights for your inventory.";
    }

    // ── Real Claude API call ───────────────────────────────────────────────────

    private String callClaude(String systemPrompt, String userMessage) throws Exception {
        Map<String, Object> body = Map.of(
            "model",      model,
            "max_tokens", maxTokens,
            "system",     systemPrompt,
            "messages",   List.of(Map.of("role", "user", "content", userMessage))
        );

        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(apiUrl))
            .timeout(Duration.ofSeconds(60))
            .header("Content-Type",      "application/json")
            .header("x-api-key",         apiKey)
            .header("anthropic-version", "2023-06-01")
            .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
            .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() != 200) {
            throw new RuntimeException("Anthropic API error " + response.statusCode() + ": " + response.body());
        }

        JsonNode root = objectMapper.readTree(response.body());
        return root.path("content").get(0).path("text").asText();
    }

    // ── Parsing helpers ────────────────────────────────────────────────────────

    private AIPrediction parsePredictionResponse(String json, String productName,
                                                  String category, AIPrediction.PredictionPeriod period) {
        try {
            String cleaned = json.trim()
                .replaceAll("(?s)```json\\s*", "")
                .replaceAll("(?s)```\\s*", "")
                .trim();

            JsonNode n = objectMapper.readTree(cleaned);
            return AIPrediction.builder()
                .productName(productName)
                .category(category)
                .period(period)
                .predictedUnitsSold(n.path("predictedUnitsSold").asInt(0))
                .predictedRevenue(dec(n, "predictedRevenue"))
                .predictedProfit(dec(n, "predictedProfit"))
                .confidenceScore(dec(n, "confidenceScore"))
                .trend(parseTrend(n.path("trend").asText("STABLE")))
                .growthRatePercent(dec(n, "growthRatePercent"))
                .recommendedRestockQty(n.path("recommendedRestockQty").asInt(0))
                .riskLevel(parseRisk(n.path("riskLevel").asText("MEDIUM")))
                .aiRationale(n.path("rationale").asText(""))
                .aiModel(model)
                .build();
        } catch (Exception e) {
            log.error("Failed to parse Claude response: {}", e.getMessage());
            throw new RuntimeException("Failed to parse Claude response", e);
        }
    }

    private BigDecimal dec(JsonNode n, String field) {
        try { return new BigDecimal(n.path(field).asText("0")).setScale(2, RoundingMode.HALF_UP); }
        catch (Exception e) { return BigDecimal.ZERO; }
    }

    private AIPrediction.Trend parseTrend(String s) {
        try { return AIPrediction.Trend.valueOf(s); } catch (Exception e) { return AIPrediction.Trend.STABLE; }
    }

    private AIPrediction.RiskLevel parseRisk(String s) {
        try { return AIPrediction.RiskLevel.valueOf(s); } catch (Exception e) { return AIPrediction.RiskLevel.MEDIUM; }
    }

    private String buildPredictionPrompt(String name, String category, BigDecimal price,
                                          int stock, List<Map<String, Object>> history,
                                          AIPrediction.PredictionPeriod period) {
        StringBuilder sb = new StringBuilder();
        sb.append("Product: ").append(name).append("\n");
        sb.append("Category: ").append(category).append("\n");
        sb.append("Current Price: ").append(price).append("\n");
        sb.append("Current Stock: ").append(stock).append(" units\n");
        sb.append("Prediction Period: ").append(period.getLabel()).append("\n");
        sb.append("Historical Monthly Sales:\n");
        if (history.isEmpty()) {
            sb.append("  No historical data (new product).\n");
        } else {
            history.forEach(m -> sb.append(String.format("  %s/%s: %s units, %s revenue\n",
                m.get("year"), m.get("month"), m.get("unitsSold"), m.get("revenue"))));
        }
        sb.append("\nGenerate prediction JSON.");
        return sb.toString();
    }

    private String formatMetrics(Map<String, Object> metrics) {
        StringBuilder sb = new StringBuilder();
        metrics.forEach((k, v) -> sb.append("- ").append(k).append(": ").append(v).append("\n"));
        return sb.toString();
    }

    private double toDouble(Object o) {
        if (o == null) return 0;
        try { return Double.parseDouble(o.toString()); } catch (Exception e) { return 0; }
    }
}
