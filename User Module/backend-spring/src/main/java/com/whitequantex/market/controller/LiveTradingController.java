package com.whitequantex.market.controller;

import com.whitequantex.market.entity.LiveStockHolding;
import com.whitequantex.market.entity.LiveTradeOrder;
import com.whitequantex.market.entity.LiveTradingWallet;
import com.whitequantex.market.repository.LiveStockHoldingRepository;
import com.whitequantex.market.repository.LiveTradeOrderRepository;
import com.whitequantex.market.repository.LiveTradingWalletRepository;
import com.whitequantex.market.service.LiveStockMarketService;
import com.whitequantex.users.service.UserRoleSyncService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

@RestController
@RequestMapping("/api/trading")
@RequiredArgsConstructor
public class LiveTradingController {

    private static final BigDecimal INITIAL_TRADING_GRANT_INR = new BigDecimal("100000.00");

    private final LiveTradingWalletRepository walletRepository;
    private final LiveStockHoldingRepository holdingRepository;
    private final LiveTradeOrderRepository orderRepository;
    private final LiveStockMarketService stockService;
    private final UserRoleSyncService userRoleSyncService;

    private String resolveUserId(String headerUserId, String queryUserId) {
        if (headerUserId != null && !headerUserId.trim().isEmpty()) return headerUserId.trim();
        if (queryUserId != null && !queryUserId.trim().isEmpty()) return queryUserId.trim();
        return "default";
    }

    private String resolveAuthenticatedUserId(String headerUserId) {
        org.springframework.security.core.Authentication auth =
                org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getPrincipal() != null
                && !"anonymousUser".equals(auth.getPrincipal())) {
            String principalStr = auth.getPrincipal().toString().trim();
            if (!principalStr.isEmpty()) return principalStr;
        }
        if (headerUserId != null) {
            String trimmed = headerUserId.trim();
            if (!trimmed.isEmpty() && !"undefined".equalsIgnoreCase(trimmed) && !"null".equalsIgnoreCase(trimmed)) {
                return trimmed;
            }
        }
        return null;
    }

    private LiveTradingWallet getOrCreateWallet(String userId) {
        return walletRepository.findByUserId(userId).orElseGet(() ->
                walletRepository.save(LiveTradingWallet.builder()
                        .userId(userId)
                        .initialGrant(INITIAL_TRADING_GRANT_INR)
                        .cashBalance(INITIAL_TRADING_GRANT_INR)
                        .locked(true)
                        .currency("INR")
                        .build())
        );
    }

    private boolean isIndianTradableStock(Map<String, Object> quote, String rawSymbol) {
        if (quote == null) return false;
        String sym = String.valueOf(quote.getOrDefault("symbol", rawSymbol)).toUpperCase(Locale.ROOT);
        String exch = String.valueOf(quote.getOrDefault("exchange", "")).toUpperCase(Locale.ROOT);
        String curr = String.valueOf(quote.getOrDefault("currency", "")).toUpperCase(Locale.ROOT);
        if (sym.startsWith("^")) return false;
        return "INR".equals(curr) || sym.endsWith(".NS") || sym.endsWith(".BO")
                || "NSE".equals(exch) || "BSE".equals(exch) || "NSI".equals(exch);
    }

    @GetMapping("/wallet")
    @Transactional
    public ResponseEntity<Map<String, Object>> getWallet(
            @RequestHeader(value = "X-WQ-User-Id", required = false) String headerUserId,
            @RequestParam(value = "userId", required = false) String queryUserId
    ) {
        String userId = resolveUserId(headerUserId, queryUserId);
        LiveTradingWallet wallet = getOrCreateWallet(userId);
        List<LiveStockHolding> holdings = holdingRepository.findByUserIdOrderByCreatedAtDesc(userId);
        long ordersCount = orderRepository.countByUserId(userId);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("wallet", wallet);
        data.put("holdings", holdings);
        data.put("ordersCount", ordersCount);
        return ResponseEntity.ok(Map.of("success", true, "data", data));
    }

    @GetMapping("/orders")
    public ResponseEntity<Map<String, Object>> getOrders(
            @RequestHeader(value = "X-WQ-User-Id", required = false) String headerUserId,
            @RequestParam(value = "userId", required = false) String queryUserId
    ) {
        String userId = resolveUserId(headerUserId, queryUserId);
        List<LiveTradeOrder> orders = orderRepository.findTop100ByUserIdOrderByCreatedAtDesc(userId);
        return ResponseEntity.ok(Map.of("success", true, "data", orders));
    }

    @PostMapping("/buy")
    @Transactional
    public ResponseEntity<Map<String, Object>> buyStock(
            @RequestHeader(value = "X-WQ-User-Id", required = false) String headerUserId,
            @RequestBody Map<String, Object> body
    ) {
        String userId = resolveAuthenticatedUserId(headerUserId);
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("success", false, "message", "Authentication required. Please sign in to place trades."));
        }
        String rawSymbol = String.valueOf(body.getOrDefault("symbol", "")).trim().toUpperCase(Locale.ROOT);
        int quantity;
        try {
            quantity = Integer.parseInt(String.valueOf(body.getOrDefault("quantity", "0")));
        } catch (NumberFormatException e) {
            quantity = 0;
        }

        if (rawSymbol.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", "Stock symbol is required"));
        }
        if (quantity < 1) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", "Quantity must be a whole number of at least 1 share"));
        }

        Map<String, Object> quote = stockService.fetchSingleQuote(rawSymbol, true);
        if (quote == null || quote.get("price") == null || ((Number) quote.get("price")).doubleValue() <= 0) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("success", false, "message", "Live price unavailable for " + rawSymbol));
        }
        if (!isIndianTradableStock(quote, rawSymbol)) {
            return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "message", "Only Indian NSE/BSE (₹) stocks can be traded with the ₹1,00,000 trading wallet."
            ));
        }

        LiveTradingWallet wallet = getOrCreateWallet(userId);
        BigDecimal livePrice = BigDecimal.valueOf(((Number) quote.get("price")).doubleValue()).setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalCost = livePrice.multiply(BigDecimal.valueOf(quantity)).setScale(2, RoundingMode.HALF_UP);

        if (wallet.getCashBalance().compareTo(totalCost) < 0) {
            return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "message", String.format("Insufficient locked trading balance. Needed ₹%,.2f, available ₹%,.2f.",
                            totalCost.doubleValue(), wallet.getCashBalance().doubleValue())
            ));
        }

        wallet.setCashBalance(wallet.getCashBalance().subtract(totalCost));
        wallet = walletRepository.save(wallet);

        String canonicalSymbol = String.valueOf(quote.getOrDefault("symbol", rawSymbol)).toUpperCase(Locale.ROOT);
        String stockName = String.valueOf(quote.getOrDefault("name", canonicalSymbol));
        String exchange = String.valueOf(quote.getOrDefault("exchange", "NSE"));

        LiveStockHolding holding = holdingRepository.findByUserIdAndSymbol(userId, canonicalSymbol).orElse(null);
        if (holding != null) {
            int totalQty = holding.getQuantity() + quantity;
            BigDecimal oldCost = holding.getBuyPrice().multiply(BigDecimal.valueOf(holding.getQuantity()));
            BigDecimal weightedAvg = oldCost.add(totalCost).divide(BigDecimal.valueOf(totalQty), 2, RoundingMode.HALF_UP);
            holding.setQuantity(totalQty);
            holding.setBuyPrice(weightedAvg);
            holding.setNotes(stockName);
        } else {
            holding = LiveStockHolding.builder()
                    .userId(userId)
                    .symbol(canonicalSymbol)
                    .buyPrice(livePrice)
                    .quantity(quantity)
                    .notes(stockName)
                    .build();
        }
        holding = holdingRepository.save(holding);

        LiveTradeOrder order = orderRepository.save(LiveTradeOrder.builder()
                .userId(userId)
                .orderNumber("ORD-BUY-" + System.currentTimeMillis() + "-" + (100 + new Random().nextInt(900)))
                .symbol(canonicalSymbol)
                .name(stockName)
                .exchange(exchange)
                .side("BUY")
                .quantity(quantity)
                .price(livePrice)
                .totalAmount(totalCost)
                .realizedPnl(BigDecimal.ZERO)
                .status("FILLED")
                .build());

        String updatedRole = "INVESTOR";
        try {
            updatedRole = userRoleSyncService.syncUserInvestorRole(UUID.fromString(userId));
        } catch (Exception ignored) {}

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("wallet", wallet);
        data.put("holding", holding);
        data.put("order", order);
        data.put("primaryRole", updatedRole);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "success", true,
                "message", String.format("Bought %d shares of %s at ₹%.2f", quantity, canonicalSymbol, livePrice.doubleValue()),
                "data", data
        ));
    }

    @PostMapping("/sell")
    @Transactional
    public ResponseEntity<Map<String, Object>> sellStock(
            @RequestHeader(value = "X-WQ-User-Id", required = false) String headerUserId,
            @RequestBody Map<String, Object> body
    ) {
        String userId = resolveAuthenticatedUserId(headerUserId);
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("success", false, "message", "Authentication required. Please sign in to place trades."));
        }
        String rawSymbol = String.valueOf(body.getOrDefault("symbol", "")).trim().toUpperCase(Locale.ROOT);
        int quantity;
        try {
            quantity = Integer.parseInt(String.valueOf(body.getOrDefault("quantity", "0")));
        } catch (NumberFormatException e) {
            quantity = 0;
        }

        if (rawSymbol.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", "Stock symbol is required"));
        }
        if (quantity < 1) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", "Quantity must be a whole number of at least 1 share"));
        }

        Map<String, Object> quote = stockService.fetchSingleQuote(rawSymbol, true);
        if (quote == null || quote.get("price") == null || ((Number) quote.get("price")).doubleValue() <= 0) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("success", false, "message", "Live price unavailable for " + rawSymbol));
        }

        String canonicalSymbol = String.valueOf(quote.getOrDefault("symbol", rawSymbol)).toUpperCase(Locale.ROOT);
        LiveStockHolding holding = holdingRepository.findByUserIdAndSymbol(userId, canonicalSymbol)
                .or(() -> holdingRepository.findByUserIdAndSymbol(userId, rawSymbol))
                .orElse(null);

        if (holding == null || holding.getQuantity() < quantity) {
            int owned = holding != null ? holding.getQuantity() : 0;
            return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "message", String.format("Insufficient shares to sell. Owned %d shares of %s.", owned, canonicalSymbol)
            ));
        }

        BigDecimal livePrice = BigDecimal.valueOf(((Number) quote.get("price")).doubleValue()).setScale(2, RoundingMode.HALF_UP);
        BigDecimal proceeds = livePrice.multiply(BigDecimal.valueOf(quantity)).setScale(2, RoundingMode.HALF_UP);
        BigDecimal realizedPnl = livePrice.subtract(holding.getBuyPrice())
                .multiply(BigDecimal.valueOf(quantity))
                .setScale(2, RoundingMode.HALF_UP);

        LiveStockHolding remainingHolding = null;
        if (holding.getQuantity() == quantity) {
            holdingRepository.delete(holding);
        } else {
            holding.setQuantity(holding.getQuantity() - quantity);
            remainingHolding = holdingRepository.save(holding);
        }

        LiveTradingWallet wallet = getOrCreateWallet(userId);
        wallet.setCashBalance(wallet.getCashBalance().add(proceeds));
        wallet = walletRepository.save(wallet);

        String stockName = String.valueOf(quote.getOrDefault("name", canonicalSymbol));
        String exchange = String.valueOf(quote.getOrDefault("exchange", "NSE"));

        LiveTradeOrder order = orderRepository.save(LiveTradeOrder.builder()
                .userId(userId)
                .orderNumber("ORD-SELL-" + System.currentTimeMillis() + "-" + (100 + new Random().nextInt(900)))
                .symbol(canonicalSymbol)
                .name(stockName)
                .exchange(exchange)
                .side("SELL")
                .quantity(quantity)
                .price(livePrice)
                .totalAmount(proceeds)
                .realizedPnl(realizedPnl)
                .status("FILLED")
                .build());

        String updatedRole = "USER";
        try {
            updatedRole = userRoleSyncService.syncUserInvestorRole(UUID.fromString(userId));
        } catch (Exception ignored) {}

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("wallet", wallet);
        data.put("holding", remainingHolding);
        data.put("order", order);
        data.put("primaryRole", updatedRole);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "success", true,
                "message", String.format("Sold %d shares of %s at ₹%.2f", quantity, canonicalSymbol, livePrice.doubleValue()),
                "data", data
        ));
    }
}
