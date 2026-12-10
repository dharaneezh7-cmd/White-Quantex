package com.whitequantex.market.repository;

import com.whitequantex.market.entity.LiveStockHolding;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface LiveStockHoldingRepository extends JpaRepository<LiveStockHolding, Long> {
    List<LiveStockHolding> findByUserIdOrderByCreatedAtDesc(String userId);
    Optional<LiveStockHolding> findByUserIdAndSymbol(String userId, String symbol);
}
