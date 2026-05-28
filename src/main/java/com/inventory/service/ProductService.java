package com.inventory.service;

import com.inventory.dto.*;
import com.inventory.exception.ResourceNotFoundException;
import com.inventory.model.Product;
import com.inventory.repository.ProductRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class ProductService {

    private final ProductRepository productRepository;

    // ─── CRUD ─────────────────────────────────────────────────────────────────

    @Transactional
    public Product createProduct(ProductCreateRequest req) {
        Product existingProduct = productRepository.findBySku(req.getSku()).orElse(null);
        if (existingProduct != null) {
            if (existingProduct.getStatus() == Product.ProductStatus.DISCONTINUED) {
                applyCreateRequest(existingProduct, req);
                existingProduct.setStatus(Product.ProductStatus.ACTIVE);
                Product restored = productRepository.save(existingProduct);
                log.info("Restored discontinued product: {} (SKU={})", restored.getName(), restored.getSku());
                return restored;
            }
            throw new IllegalArgumentException("SKU '" + req.getSku() + "' already exists");
        }

        Product product = Product.builder()
            .name(req.getName())
            .sku(req.getSku())
            .description(req.getDescription())
            .category(req.getCategory())
            .price(req.getPrice())
            .costPrice(req.getCostPrice())
            .quantity(req.getQuantity())
            .reorderLevel(req.getReorderLevel())
            .reorderQuantity(req.getReorderQuantity() != null ? req.getReorderQuantity()
                             : req.getReorderLevel() * 2)
            .supplierName(req.getSupplierName())
            .supplierEmail(req.getSupplierEmail())
            .imageUrl(req.getImageUrl())
            .barcode(req.getBarcode())
            .weightKg(req.getWeightKg())
            .location(req.getLocation())
            .status(Product.ProductStatus.ACTIVE)
            .build();

        Product saved = productRepository.save(product);
        log.info("Created product: {} (SKU={})", saved.getName(), saved.getSku());
        return saved;
    }

    private void applyCreateRequest(Product product, ProductCreateRequest req) {
        product.setName(req.getName());
        product.setDescription(req.getDescription());
        product.setCategory(req.getCategory());
        product.setPrice(req.getPrice());
        product.setCostPrice(req.getCostPrice());
        product.setQuantity(req.getQuantity());
        product.setReorderLevel(req.getReorderLevel());
        product.setReorderQuantity(req.getReorderQuantity() != null
            ? req.getReorderQuantity()
            : req.getReorderLevel() * 2);
        product.setSupplierName(req.getSupplierName());
        product.setSupplierEmail(req.getSupplierEmail());
        product.setImageUrl(req.getImageUrl());
        product.setBarcode(req.getBarcode());
        product.setWeightKg(req.getWeightKg());
        product.setLocation(req.getLocation());
    }

    public Product getProduct(Long id) {
        return productRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Product", "id", id));
    }

    public Product getProductBySku(String sku) {
        return productRepository.findBySku(sku)
            .orElseThrow(() -> new ResourceNotFoundException("Product", "sku", sku));
    }

    public Page<Product> getAllProducts(String category, String search, Pageable pageable) {
        if (category != null || search != null) {
            return productRepository.findByFilters(category, search, pageable);
        }
        return productRepository.findByStatus(Product.ProductStatus.ACTIVE, pageable);
    }

    @Transactional
    public Product updateProduct(Long id, ProductUpdateRequest req) {
        Product product = getProduct(id);

        if (req.getName() != null) product.setName(req.getName());
        if (req.getDescription() != null) product.setDescription(req.getDescription());
        if (req.getCategory() != null) product.setCategory(req.getCategory());
        if (req.getPrice() != null) product.setPrice(req.getPrice());
        if (req.getCostPrice() != null) product.setCostPrice(req.getCostPrice());
        if (req.getQuantity() != null) product.setQuantity(req.getQuantity());
        if (req.getReorderLevel() != null) product.setReorderLevel(req.getReorderLevel());
        if (req.getReorderQuantity() != null) product.setReorderQuantity(req.getReorderQuantity());
        if (req.getSupplierName() != null) product.setSupplierName(req.getSupplierName());
        if (req.getSupplierEmail() != null) product.setSupplierEmail(req.getSupplierEmail());
        if (req.getImageUrl() != null) product.setImageUrl(req.getImageUrl());
        if (req.getBarcode() != null) product.setBarcode(req.getBarcode());
        if (req.getWeightKg() != null) product.setWeightKg(req.getWeightKg());
        if (req.getLocation() != null) product.setLocation(req.getLocation());
        if (req.getStatus() != null) product.setStatus(req.getStatus());
        normalizeStockStatus(product);

        return productRepository.save(product);
    }

    @Transactional
    public void deleteProduct(Long id) {
        Product product = getProduct(id);
        product.setStatus(Product.ProductStatus.DISCONTINUED);
        productRepository.save(product);
        log.info("Discontinued product id={}", id);
    }

    // ─── Stock Management ─────────────────────────────────────────────────────

    @Transactional
    public Product adjustStock(Long id, StockAdjustRequest req) {
        Product product = getProduct(id);
        int qty = req.getQuantity();

        switch (req.getType().toUpperCase()) {
            case "ADD" -> {
                int updated = productRepository.addStock(id, qty);
                if (updated == 0) throw new IllegalStateException("Failed to add stock");
                log.info("Added {} units to product id={}", qty, id);
            }
            case "REMOVE" -> {
                if (product.getQuantity() < qty) {
                    throw new IllegalArgumentException(
                        "Insufficient stock. Available: " + product.getQuantity());
                }
                int updated = productRepository.deductStock(id, qty);
                if (updated == 0) throw new IllegalStateException("Failed to deduct stock");
                log.info("Removed {} units from product id={}", qty, id);
            }
            case "SET" -> {
                product.setQuantity(qty);
                productRepository.save(product);
                log.info("Set product id={} stock to {}", id, qty);
            }
            default -> throw new IllegalArgumentException("Invalid stock adjustment type: " + req.getType());
        }

        // Update status based on new stock level
        product = getProduct(id);
        normalizeStockStatus(product);
        productRepository.save(product);

        return getProduct(id);
    }

    private void normalizeStockStatus(Product product) {
        if (product.getQuantity() == null || product.getStatus() == Product.ProductStatus.DISCONTINUED) {
            return;
        }
        if (product.getQuantity() == 0) {
            product.setStatus(Product.ProductStatus.OUT_OF_STOCK);
        } else if (product.getStatus() == Product.ProductStatus.OUT_OF_STOCK) {
            product.setStatus(Product.ProductStatus.ACTIVE);
        }
    }

    // ─── Analytics Helpers ────────────────────────────────────────────────────

    public List<Product> getLowStockProducts() {
        return productRepository.findLowStockProducts();
    }

    public List<Product> getOutOfStockProducts() {
        return productRepository.findOutOfStockProducts();
    }

    public List<String> getAllCategories() {
        return productRepository.findAllCategories();
    }

    public BigDecimal getTotalInventoryValue() {
        BigDecimal val = productRepository.calculateTotalInventoryValue();
        return val != null ? val : BigDecimal.ZERO;
    }

    public long countActiveProducts() {
        return productRepository.countActiveProducts();
    }

    public long countLowStockProducts() {
        return productRepository.countLowStockProducts();
    }

    public long countOutOfStockProducts() {
        return productRepository.countOutOfStockProducts();
    }

    public List<Product> getProductsByCategory(String category) {
        return productRepository.findByCategoryIgnoreCase(category);
    }
}
