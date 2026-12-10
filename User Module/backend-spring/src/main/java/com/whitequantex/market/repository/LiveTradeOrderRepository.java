package com.whitequantex.market.repository;

import com.whitequantex.market.entity.LiveTradeOrder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface LiveTradeOrderRepository extends JpaRepository<LiveTradeOrder, Long> {
    List<LiveTradeOrder> findTop100ByUserIdOrderByCreatedAtDesc(String userId);
    long countByUserId(String userId);
}
