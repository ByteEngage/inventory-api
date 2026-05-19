package com.inventory.repository;

import com.inventory.model.AIPrediction;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AIPredictionRepository extends JpaRepository<AIPrediction, Long> {
    List<AIPrediction> findByProductIdOrderByCreatedAtDesc(Long productId, Pageable pageable);
    List<AIPrediction> findByPeriodOrderByCreatedAtDesc(AIPrediction.PredictionPeriod period, Pageable pageable);
    Optional<AIPrediction> findFirstByProductIdAndPeriodOrderByCreatedAtDesc(Long productId, AIPrediction.PredictionPeriod period);
}
