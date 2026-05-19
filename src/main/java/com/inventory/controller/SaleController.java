package com.inventory.controller;

import com.inventory.dto.*;
import com.inventory.model.Sale;
import com.inventory.service.SaleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/sales")
@RequiredArgsConstructor
@Tag(name = "Sales", description = "Sales recording, history, and analytics")
public class SaleController {

    private final SaleService saleService;

    @PostMapping
    @Operation(summary = "Record a new sale")
    public ResponseEntity<ApiResponse<Sale>> recordSale(@Valid @RequestBody SaleCreateRequest req) {
        Sale sale = saleService.recordSale(req);
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.created("Sale recorded successfully", sale));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a sale by ID")
    public ResponseEntity<ApiResponse<Sale>> getSale(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(saleService.getSale(id)));
    }

    @GetMapping("/product/{productId}")
    @Operation(summary = "Get all sales for a specific product")
    public ResponseEntity<ApiResponse<Page<Sale>>> getSalesByProduct(
            @PathVariable Long productId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Page<Sale> sales = saleService.getSalesByProduct(
            productId, PageRequest.of(page, size, Sort.by("saleDate").descending()));
        return ResponseEntity.ok(ApiResponse.ok(sales));
    }

    @GetMapping("/between")
    @Operation(summary = "Get sales between two dates")
    public ResponseEntity<ApiResponse<List<Sale>>> getSalesBetween(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to) {
        return ResponseEntity.ok(ApiResponse.ok(saleService.getSalesBetween(from, to)));
    }

    @GetMapping("/top-sellers")
    @Operation(summary = "Get top-selling products for a date range")
    public ResponseEntity<ApiResponse<List<SaleSummaryDTO>>> getTopSellers(
            @RequestParam(defaultValue = "10") int limit,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to) {

        LocalDateTime dateFrom = from != null ? from : LocalDateTime.now().minusDays(30);
        LocalDateTime dateTo = to != null ? to : LocalDateTime.now();
        return ResponseEntity.ok(ApiResponse.ok(saleService.getTopSellers(limit, dateFrom, dateTo)));
    }

    @GetMapping("/kpis")
    @Operation(summary = "Get sales KPIs (revenue, profit, count)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getKpis() {
        Map<String, Object> kpis = Map.of(
            "revenueToday", saleService.getRevenueToday(),
            "revenueThisMonth", saleService.getRevenueThisMonth(),
            "revenueThisYear", saleService.getRevenueThisYear(),
            "profitThisMonth", saleService.getProfitThisMonth(),
            "profitMarginThisMonth", saleService.getProfitMarginThisMonth(),
            "salesToday", saleService.getSalesCountToday(),
            "salesThisMonth", saleService.getSalesCountThisMonth()
        );
        return ResponseEntity.ok(ApiResponse.ok(kpis));
    }

    @GetMapping("/by-channel")
    @Operation(summary = "Revenue breakdown by sales channel")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getRevenueByChannel(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to) {
        LocalDateTime dateFrom = from != null ? from : LocalDateTime.now().withDayOfMonth(1).toLocalDate().atStartOfDay();
        LocalDateTime dateTo = to != null ? to : LocalDateTime.now();
        return ResponseEntity.ok(ApiResponse.ok(saleService.getRevenueByChannel(dateFrom, dateTo)));
    }

    @GetMapping("/category-stats")
    @Operation(summary = "Sales and revenue stats grouped by category")
    public ResponseEntity<ApiResponse<List<CategoryStatsDTO>>> getCategoryStats(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to) {
        LocalDateTime dateFrom = from != null ? from : LocalDateTime.now().withDayOfMonth(1).toLocalDate().atStartOfDay();
        LocalDateTime dateTo = to != null ? to : LocalDateTime.now();
        return ResponseEntity.ok(ApiResponse.ok(saleService.getCategoryStats(dateFrom, dateTo)));
    }

    @GetMapping("/history/{productId}/monthly")
    @Operation(summary = "Get monthly sales history for a product (used for AI prediction input)")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getMonthlySalesHistory(
            @PathVariable Long productId) {
        return ResponseEntity.ok(ApiResponse.ok(saleService.getMonthlySalesHistory(productId)));
    }
}
