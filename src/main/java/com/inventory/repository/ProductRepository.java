package com.inventory.repository;

import com.inventory.model.Product;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@Repository
public interface ProductRepository extends JpaRepository<Product, Long> {

    Optional<Product> findBySku(String sku);

    boolean existsBySku(String sku);

    Page<Product> findByStatus(Product.ProductStatus status, Pageable pageable);

    Page<Product> findByCategoryIgnoreCase(String category, Pageable pageable);

    Page<Product> findByNameContainingIgnoreCaseOrSkuContainingIgnoreCase(
        String name, String sku, Pageable pageable);

    @Query("SELECT p FROM Product p WHERE p.quantity <= p.reorderLevel AND p.status = 'ACTIVE'")
    List<Product> findLowStockProducts();

    @Query("SELECT p FROM Product p WHERE p.quantity = 0 AND p.status = 'ACTIVE'")
    List<Product> findOutOfStockProducts();

    @Query("SELECT DISTINCT p.category FROM Product p ORDER BY p.category")
    List<String> findAllCategories();

    @Query("SELECT COUNT(p) FROM Product p WHERE p.quantity <= p.reorderLevel AND p.status = 'ACTIVE'")
    Long countLowStockProducts();

    @Query("SELECT COUNT(p) FROM Product p WHERE p.quantity = 0 AND p.status = 'ACTIVE'")
    Long countOutOfStockProducts();

    @Query("SELECT SUM(p.price * p.quantity) FROM Product p WHERE p.status = 'ACTIVE'")
    BigDecimal calculateTotalInventoryValue();

    @Query("""
        SELECT p FROM Product p
        WHERE p.status = 'ACTIVE'
          AND (:category IS NULL OR LOWER(p.category) = LOWER(:category))
          AND (:search IS NULL OR LOWER(p.name) LIKE LOWER(CONCAT('%', :search, '%'))
               OR LOWER(p.sku) LIKE LOWER(CONCAT('%', :search, '%')))
        """)
    Page<Product> findByFilters(
        @Param("category") String category,
        @Param("search") String search,
        Pageable pageable);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Product p SET p.quantity = p.quantity + :qty WHERE p.id = :id")
    int addStock(@Param("id") Long id, @Param("qty") int qty);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Product p SET p.quantity = p.quantity - :qty WHERE p.id = :id AND p.quantity >= :qty")
    int deductStock(@Param("id") Long id, @Param("qty") int qty);

    List<Product> findByCategoryIgnoreCase(String category);

    @Query("SELECT COUNT(p) FROM Product p WHERE p.status = 'ACTIVE'")
    Long countActiveProducts();
}
