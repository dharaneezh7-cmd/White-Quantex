package com.whitequantex.users.service;

import com.whitequantex.explore.entity.CorporatePositionEntity;
import com.whitequantex.explore.repository.CorporatePositionRepository;
import com.whitequantex.market.entity.LiveStockHolding;
import com.whitequantex.market.repository.LiveStockHoldingRepository;
import com.whitequantex.users.entity.UserEntity;
import com.whitequantex.users.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("UserRoleSyncService unit tests")
class UserRoleSyncServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private CorporatePositionRepository corporatePositionRepository;

    @Mock
    private LiveStockHoldingRepository liveStockHoldingRepository;

    @InjectMocks
    private UserRoleSyncService userRoleSyncService;

    private UserEntity userWithRole(UUID id, String role) {
        return UserEntity.builder()
                .id(id)
                .email("test@whitequantex.com")
                .primaryRole(role)
                .build();
    }

    @Test
    @DisplayName("Should promote USER to INVESTOR when user holds corporate or venture shares")
    void shouldPromoteToInvestorWithCorporateShares() {
        UUID userId = UUID.randomUUID();
        UserEntity user = userWithRole(userId, "USER");
        CorporatePositionEntity position = CorporatePositionEntity.builder()
                .userId(userId)
                .shares(10L)
                .build();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(corporatePositionRepository.findByUserId(userId)).thenReturn(List.of(position));
        when(liveStockHoldingRepository.findByUserIdOrderByCreatedAtDesc(userId.toString())).thenReturn(List.of());

        String result = userRoleSyncService.syncUserInvestorRole(userId);

        assertThat(result).isEqualTo("INVESTOR");
        assertThat(user.getPrimaryRole()).isEqualTo("INVESTOR");
        verify(userRepository).save(user);
    }

    @Test
    @DisplayName("Should promote USER to INVESTOR when user holds market stock shares")
    void shouldPromoteToInvestorWithMarketShares() {
        UUID userId = UUID.randomUUID();
        UserEntity user = userWithRole(userId, "USER");
        LiveStockHolding holding = LiveStockHolding.builder()
                .userId(userId.toString())
                .quantity(5)
                .build();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(corporatePositionRepository.findByUserId(userId)).thenReturn(List.of());
        when(liveStockHoldingRepository.findByUserIdOrderByCreatedAtDesc(userId.toString())).thenReturn(List.of(holding));

        String result = userRoleSyncService.syncUserInvestorRole(userId);

        assertThat(result).isEqualTo("INVESTOR");
        verify(userRepository).save(user);
    }

    @Test
    @DisplayName("Should demote INVESTOR back to USER when all positions are zero or empty")
    void shouldDemoteToUserWhenNoActiveHoldings() {
        UUID userId = UUID.randomUUID();
        UserEntity user = userWithRole(userId, "INVESTOR");
        CorporatePositionEntity emptyPos = CorporatePositionEntity.builder().userId(userId).shares(0L).build();
        LiveStockHolding emptyHolding = LiveStockHolding.builder().userId(userId.toString()).quantity(0).build();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(corporatePositionRepository.findByUserId(userId)).thenReturn(List.of(emptyPos));
        when(liveStockHoldingRepository.findByUserIdOrderByCreatedAtDesc(userId.toString())).thenReturn(List.of(emptyHolding));

        String result = userRoleSyncService.syncUserInvestorRole(userId);

        assertThat(result).isEqualTo("USER");
        assertThat(user.getPrimaryRole()).isEqualTo("USER");
        verify(userRepository).save(user);
    }

    @Test
    @DisplayName("Should preserve ADMIN role without querying holdings or saving")
    void shouldPreserveAdminRole() {
        UUID userId = UUID.randomUUID();
        UserEntity admin = userWithRole(userId, "ADMIN");

        when(userRepository.findById(userId)).thenReturn(Optional.of(admin));

        String result = userRoleSyncService.syncUserInvestorRole(userId);

        assertThat(result).isEqualTo("ADMIN");
        verify(userRepository, never()).save(admin);
    }

    @Test
    @DisplayName("Should return USER when userId is null or user is not found")
    void shouldReturnUserForNullOrMissingUser() {
        assertThat(userRoleSyncService.syncUserInvestorRole(null)).isEqualTo("USER");

        UUID missingId = UUID.randomUUID();
        when(userRepository.findById(missingId)).thenReturn(Optional.empty());
        assertThat(userRoleSyncService.syncUserInvestorRole(missingId)).isEqualTo("USER");
    }

    @Test
    @DisplayName("Should not save when user already has the matching role")
    void shouldNotSaveWhenRoleUnchanged() {
        UUID userId = UUID.randomUUID();
        UserEntity user = userWithRole(userId, "USER");

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(corporatePositionRepository.findByUserId(userId)).thenReturn(List.of());
        when(liveStockHoldingRepository.findByUserIdOrderByCreatedAtDesc(userId.toString())).thenReturn(List.of());

        String result = userRoleSyncService.syncUserInvestorRole(userId);

        assertThat(result).isEqualTo("USER");
        verify(userRepository, never()).save(user);
    }
}
