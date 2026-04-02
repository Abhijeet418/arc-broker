package com.broker.trade.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "trades")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Trade {

    @Id
    @Column(name = "trade_id")
    private UUID tradeId;

    @Column(name = "broker_order_id", nullable = false)
    private UUID brokerOrderId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "exchange_trade_id", nullable = false, unique = true)
    private UUID exchangeTradeId;

    @Column(nullable = false, length = 20)
    private String ticker;

    @Column(nullable = false, length = 4)
    private String side;

    @Column(nullable = false)
    private long price;

    @Column(nullable = false)
    private long qty;

    @Column(name = "traded_at", nullable = false)
    private Instant tradedAt;
}
