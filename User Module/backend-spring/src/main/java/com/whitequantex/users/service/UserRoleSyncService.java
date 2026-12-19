package com.whitequantex.users.service;

import com.whitequantex.explore.repository.CorporatePositionRepository;
import com.whitequantex.market.repository.LiveStockHoldingRepository;
import com.whitequantex.users.entity.UserEntity;
import com.whitequantex.users.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UserRoleSyncService {

    private final UserRepository userRepository;
    private final CorporatePositionRepository corporatePositionRepository;
    private final LiveStockHoldingRepository liveStockHoldingRepository;

    /**
     * Synchronizes a user's primaryRole between USER and INVESTOR based on active holdings
     * across Explore, Ventures, and the Stock Market. ADMIN accounts are preserved.
     */
    public String syncUserInvestorRole(UUID userId) {
        if (userId == null) return "USER";
        UserEntity user = userRepository.findById(userId).orElse(null);
        if (user == null) return "USER";

        String currentRole = user.getPrimaryRole() != null ? user.getPrimaryRole().trim().toUpperCase() : "USER";
        if ("ADMIN".equals(currentRole)) {
            return "ADMIN";
        }

        boolean hasCorporateOrVentureShares = corporatePositionRepository.findByUserId(userId).stream()
                .anyMatch(p -> p.getShares() != null && p.getShares() > 0);

        boolean hasMarketShares = liveStockHoldingRepository.findByUserIdOrderByCreatedAtDesc(userId.toString()).stream()
                .anyMatch(h -> h.getQuantity() != null && h.getQuantity() > 0);

        String targetRole = (hasCorporateOrVentureShares || hasMarketShares) ? "INVESTOR" : "USER";
        if (!targetRole.equals(currentRole)) {
            user.setPrimaryRole(targetRole);
            userRepository.save(user);
        }
        return targetRole;
    }
}
