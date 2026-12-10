package com.whitequantex.market.entity;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "live_trade_orders")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LiveTradeOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, length = 128)
    private String userId;

    @Column(name = "order_number", nullable = false, unique = true, length = 64)
    private String orderNumber;

    @Column(name = "symbol", nullable = false, length = 32)
    private String symbol;

    @Column(name = "name", length = 255)
    private String name;

    @Column(name = "exchange", nullable = false, length = 32)
    private String exchange;

    @Column(name = "side", nullable = false, length = 16)
    private String side;

    @Column(name = "quantity", nullable = false)
    private Integer quantity;

    @Column(name = "price", nullable = false, precision = 15, scale = 2)
    private BigDecimal price;

    @Column(name = "total_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal totalAmount;

    @Column(name = "realized_pnl", nullable = false, precision = 15, scale = 2)
    private BigDecimal realizedPnl;

    @Column(name = "status", nullable = false, length = 32)
    private String status;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @JsonProperty("_id")
    public String getLegacyId() {
        return id != null ? String.valueOf(id) : null;
    }

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) this.createdAt = LocalDateTime.now();
        if (this.exchange == null) this.exchange = "NSE";
        if (this.realizedPnl == null) this.realizedPnl = BigDecimal.ZERO;
        if (this.status == null) this.status = "FILLED";
    }
}
