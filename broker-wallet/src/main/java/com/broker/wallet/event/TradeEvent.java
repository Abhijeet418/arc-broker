package com.broker.wallet.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

/**
 * Consumed from Kafka topic: trade.events
 * Published by: broker-order (on webhook receipt from exchange)
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TradeEvent {

    private UUID tradeId;
    private UUID brokerOrderId;
    private UUID userId;
    private String ticker;
    private String side;        // BUY or SELL
    private long price;         // in paise
    private long qty;
    private long lockedAmount;  // how much was locked for this order
    private long filledCost;    // cumulative cost of all fills so far
    private long totalFilledQty; // total filled so far (including this trade) — matches broker-order field name
    private long filledQty;     // alias: backwards compat
    private long orderQty;      // original order qty

    /** Return whichever field is populated (broker-order sends totalFilledQty) */
    public long getEffectiveFilledQty() {
        return totalFilledQty > 0 ? totalFilledQty : filledQty;
    }
    private Instant tradedAt;
}
