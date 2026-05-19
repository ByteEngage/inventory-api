package com.inventory.repository;

import com.inventory.model.Sale;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Sale repository.
 *
 * All date-grouping queries use Hibernate 6 HQL cast/extract syntax which maps
 * to SQL Server's CAST(... AS date), YEAR(), and MONTH() functions correctly.
 * No H2-specific FUNCTION('DATE', ...) calls remain.
 */
@Repository
public interface SaleRepository extends JpaRepository<Sale, Long> {

    Page<Sale> findByProductId(Long productId, Pageable pageable);

    List<Sale> findByProductIdAndSaleDateBetween(Long productId, LocalDateTime from, LocalDateTime to);

    @Query("SELECT s FROM Sale s WHERE s.saleDate BETWEEN :from AND :to ORDER BY s.saleDate DESC")
    List<Sale> findSalesBetween(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    // ─── Aggregate Revenue ───────────────────────────────────────────────────

    @Query("SELECT COALESCE(SUM(s.totalAmount), 0) FROM Sale s WHERE s.saleDate BETWEEN :from AND :to")
    BigDecimal sumRevenueBetween(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    @Query("SELECT COALESCE(SUM(s.profit), 0) FROM Sale s WHERE s.saleDate BETWEEN :from AND :to")
    BigDecimal sumProfitBetween(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    @Query("SELECT COUNT(s) FROM Sale s WHERE s.saleDate BETWEEN :from AND :to")
    Long countSalesBetween(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    @Query("SELECT COALESCE(SUM(s.quantitySold), 0) FROM Sale s WHERE s.saleDate BETWEEN :from AND :to")
    Long sumUnitsSoldBetween(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    // ─── Per-product ─────────────────────────────────────────────────────────

    @Query("""
        SELECT COALESCE(SUM(s.totalAmount), 0)
        FROM Sale s
        WHERE s.productId = :pid AND s.saleDate BETWEEN :from AND :to
        """)
    BigDecimal sumRevenueByProductBetween(@Param("pid") Long productId,
                                          @Param("from") LocalDateTime from,
                                          @Param("to") LocalDateTime to);

    @Query("""
        SELECT COALESCE(SUM(s.quantitySold), 0)
        FROM Sale s
        WHERE s.productId = :pid AND s.saleDate BETWEEN :from AND :to
        """)
    Long sumUnitsByProductBetween(@Param("pid") Long productId,
                                  @Param("from") LocalDateTime from,
                                  @Param("to") LocalDateTime to);

    // ─── Top Sellers ─────────────────────────────────────────────────────────

    @Query("""
        SELECT s.productId, p.name, p.category,
               COUNT(s), SUM(s.quantitySold), SUM(s.totalAmount),
               SUM(s.profit), AVG(s.totalAmount)
        FROM Sale s JOIN s.product p
        WHERE s.saleDate BETWEEN :from AND :to
        GROUP BY s.productId, p.name, p.category
        ORDER BY SUM(s.totalAmount) DESC
        """)
    List<Object[]> findTopSellersBetween(@Param("from") LocalDateTime from,
                                         @Param("to") LocalDateTime to,
                                         Pageable pageable);

    // ─── Daily Sales ─────────────────────────────────────────────────────────
    // cast(s.saleDate as LocalDate) → Hibernate 6 HQL → SQL Server: CAST(saleDate AS date)

    @Query("""
        SELECT cast(s.saleDate as LocalDate),
               SUM(s.totalAmount), SUM(s.quantitySold), COUNT(s)
        FROM Sale s
        WHERE s.saleDate BETWEEN :from AND :to
        GROUP BY cast(s.saleDate as LocalDate)
        ORDER BY cast(s.saleDate as LocalDate)
        """)
    List<Object[]> findDailySalesBetween(@Param("from") LocalDateTime from,
                                         @Param("to") LocalDateTime to);

    // ─── Monthly Sales per Product ────────────────────────────────────────────
    // YEAR() / MONTH() are standard JPQL functions; Hibernate maps them to
    // SQL Server's built-in YEAR() / MONTH() scalar functions.

    @Query("""
        SELECT YEAR(s.saleDate), MONTH(s.saleDate),
               SUM(s.totalAmount), SUM(s.quantitySold), COUNT(s)
        FROM Sale s
        WHERE s.productId = :pid
        GROUP BY YEAR(s.saleDate), MONTH(s.saleDate)
        ORDER BY YEAR(s.saleDate), MONTH(s.saleDate)
        """)
    List<Object[]> findMonthlySalesForProduct(@Param("pid") Long productId);

    // ─── Channel Breakdown ────────────────────────────────────────────────────

    @Query("""
        SELECT s.channel, COUNT(s), SUM(s.totalAmount)
        FROM Sale s
        WHERE s.saleDate BETWEEN :from AND :to
        GROUP BY s.channel
        """)
    List<Object[]> findRevenueByChannel(@Param("from") LocalDateTime from,
                                        @Param("to") LocalDateTime to);

    // ─── Category Revenue ─────────────────────────────────────────────────────

    @Query("""
        SELECT p.category, COUNT(s), SUM(s.quantitySold), SUM(s.totalAmount), SUM(s.profit)
        FROM Sale s JOIN s.product p
        WHERE s.saleDate BETWEEN :from AND :to
        GROUP BY p.category
        ORDER BY SUM(s.totalAmount) DESC
        """)
    List<Object[]> findRevenueByCategoryBetween(@Param("from") LocalDateTime from,
                                                @Param("to") LocalDateTime to);
}
