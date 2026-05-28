package com.inventory;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.inventory.dto.*;
import com.inventory.model.AIPrediction;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class InventoryApiIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;

    private static String adminToken;
    private static Long createdProductId;

    // ─── Auth ───────────────────────────────────────────────────────────────

    @Test @Order(1)
    void loginAsAdmin_shouldReturnJwtToken() throws Exception {
        LoginRequest req = LoginRequest.builder()
            .username("admin").password("Admin@123").build();

        MvcResult result = mvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(req)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.token").exists())
            .andReturn();

        var body = mapper.readTree(result.getResponse().getContentAsString());
        adminToken = body.path("data").path("token").asText();
        assertNotNull(adminToken);
        assertFalse(adminToken.isBlank());
    }

    @Test @Order(2)
    void loginWithBadCredentials_shouldReturn401() throws Exception {
        LoginRequest req = LoginRequest.builder()
            .username("admin").password("wrongpassword").build();

        mvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(req)))
            .andExpect(status().isUnauthorized());
    }

    // ─── Products ────────────────────────────────────────────────────────────

    @Test @Order(3)
    void getProducts_unauthenticated_shouldReturn401() throws Exception {
        mvc.perform(get("/api/v1/products"))
            .andExpect(status().isUnauthorized());
    }

    @Test @Order(4)
    void getProducts_authenticated_shouldReturnList() throws Exception {
        mvc.perform(get("/api/v1/products")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.content").isArray());
    }

    @Test @Order(5)
    void createProduct_validRequest_shouldReturn201() throws Exception {
        ProductCreateRequest req = ProductCreateRequest.builder()
            .name("Test Widget Pro")
            .sku("TEST-WIDG-PRO")
            .category("Electronics")
            .price(new BigDecimal("299.99"))
            .costPrice(new BigDecimal("120.00"))
            .quantity(50)
            .reorderLevel(10)
            .reorderQuantity(30)
            .supplierName("Test Supplier")
            .supplierEmail("supplier@test.com")
            .build();

        MvcResult result = mvc.perform(post("/api/v1/products")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(req)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.id").exists())
            .andExpect(jsonPath("$.data.sku").value("TEST-WIDG-PRO"))
            .andReturn();

        var body = mapper.readTree(result.getResponse().getContentAsString());
        createdProductId = body.path("data").path("id").asLong();
        assertTrue(createdProductId > 0);
    }

    @Test @Order(6)
    void createProduct_duplicateSku_shouldReturn400() throws Exception {
        ProductCreateRequest req = ProductCreateRequest.builder()
            .name("Duplicate SKU Product").sku("TEST-WIDG-PRO")
            .category("Electronics").price(new BigDecimal("99.99"))
            .costPrice(new BigDecimal("50.00")).quantity(10).reorderLevel(5).build();

        mvc.perform(post("/api/v1/products")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(req)))
            .andExpect(status().isBadRequest());
    }

    @Test @Order(7)
    void getProductById_shouldReturnProduct() throws Exception {
        mvc.perform(get("/api/v1/products/" + createdProductId)
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(createdProductId))
            .andExpect(jsonPath("$.data.name").value("Test Widget Pro"));
    }

    @Test @Order(8)
    void updateProduct_shouldReturnUpdatedProduct() throws Exception {
        ProductUpdateRequest outOfStockReq = ProductUpdateRequest.builder()
            .quantity(0)
            .status(com.inventory.model.Product.ProductStatus.ACTIVE)
            .build();

        mvc.perform(put("/api/v1/products/" + createdProductId)
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(outOfStockReq)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.quantity").value(0))
            .andExpect(jsonPath("$.data.status").value("OUT_OF_STOCK"));

        ProductUpdateRequest req = ProductUpdateRequest.builder()
            .price(new BigDecimal("349.99"))
            .quantity(42)
            .status(com.inventory.model.Product.ProductStatus.OUT_OF_STOCK)
            .build();

        mvc.perform(put("/api/v1/products/" + createdProductId)
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(req)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.price").value(349.99))
            .andExpect(jsonPath("$.data.quantity").value(42))
            .andExpect(jsonPath("$.data.status").value("ACTIVE"));
    }

    @Test @Order(9)
    void adjustStock_addType_shouldIncreaseQuantity() throws Exception {
        StockAdjustRequest req = StockAdjustRequest.builder()
            .type("ADD").quantity(25).reason("Restocked from supplier").build();

        mvc.perform(patch("/api/v1/products/" + createdProductId + "/stock")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(req)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.quantity").value(67));
    }

    @Test @Order(10)
    void getLowStockProducts_shouldReturnList() throws Exception {
        mvc.perform(get("/api/v1/products/low-stock")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data").isArray());
    }

    @Test @Order(11)
    void getCategories_shouldReturnDistinctList() throws Exception {
        mvc.perform(get("/api/v1/products/categories")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data", not(empty())));
    }

    // ─── Sales ───────────────────────────────────────────────────────────────

    @Test @Order(12)
    void recordSale_validRequest_shouldReturn201() throws Exception {
        SaleCreateRequest req = SaleCreateRequest.builder()
            .productId(createdProductId)
            .quantitySold(3)
            .unitPrice(new BigDecimal("349.99"))
            .channel(com.inventory.model.Sale.SaleChannel.ONLINE)
            .customerName("Jane Smith")
            .customerEmail("jane@example.com")
            .build();

        mvc.perform(post("/api/v1/sales")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(req)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.invoiceNumber").exists())
            .andExpect(jsonPath("$.data.totalAmount").value(1049.97));
    }

    @Test @Order(13)
    void getSalesKpis_shouldReturnMetrics() throws Exception {
        mvc.perform(get("/api/v1/sales/kpis")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.revenueToday").exists())
            .andExpect(jsonPath("$.data.profitThisMonth").exists());
    }

    @Test @Order(14)
    void getTopSellers_shouldReturnRankedList() throws Exception {
        mvc.perform(get("/api/v1/sales/top-sellers?limit=5")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data").isArray());
    }

    // ─── Dashboard ───────────────────────────────────────────────────────────

    @Test @Order(15)
    void dashboardHealth_shouldBePublicAndReturnUp() throws Exception {
        mvc.perform(get("/api/v1/dashboard/health"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("UP"));
    }

    @Test @Order(16)
    void dashboardSummary_authenticated_shouldReturnFullSummary() throws Exception {
        mvc.perform(get("/api/v1/dashboard/summary")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalProducts").isNumber())
            .andExpect(jsonPath("$.data.activeProducts").isNumber())
            .andExpect(jsonPath("$.data.revenueThisMonth").isNumber());
    }

    // ─── Predictions ─────────────────────────────────────────────────────────

    @Test @Order(17)
    void getPredictionHistory_shouldReturnEmptyOrList() throws Exception {
        mvc.perform(get("/api/v1/predictions/product/" + createdProductId + "/history")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data").isArray());
    }

    @Test @Order(18)
    void getLowStockAlerts_shouldReturnAlerts() throws Exception {
        mvc.perform(get("/api/v1/predictions/low-stock-alerts")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data").isArray());
    }

    // ─── Cleanup ─────────────────────────────────────────────────────────────

    @Test @Order(19)
    void deleteProduct_shouldRemoveFromActiveInventoryAndPreserveRecord() throws Exception {
        mvc.perform(delete("/api/v1/products/" + createdProductId)
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.message").value("Product deleted"));

        mvc.perform(get("/api/v1/products/" + createdProductId)
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("DISCONTINUED"));

        mvc.perform(get("/api/v1/products")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[*].status", everyItem(not("DISCONTINUED"))));
    }

    @Test @Order(20)
    void createProduct_withDiscontinuedSku_shouldRestoreProduct() throws Exception {
        ProductCreateRequest req = ProductCreateRequest.builder()
            .name("Restored Test Widget")
            .sku("TEST-WIDG-PRO")
            .category("Electronics")
            .price(new BigDecimal("399.99"))
            .costPrice(new BigDecimal("150.00"))
            .quantity(20)
            .reorderLevel(5)
            .build();

        mvc.perform(post("/api/v1/products")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(req)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.id").value(createdProductId))
            .andExpect(jsonPath("$.data.name").value("Restored Test Widget"))
            .andExpect(jsonPath("$.data.status").value("ACTIVE"));
    }
}
