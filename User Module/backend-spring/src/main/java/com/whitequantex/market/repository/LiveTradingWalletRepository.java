package com.whitequantex.market.repository;

import com.whitequantex.market.entity.LiveTradingWallet;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface LiveTradingWalletRepository extends JpaRepository<LiveTradingWallet, Long> {
    Optional<LiveTradingWallet> findByUserId(String userId);
}
