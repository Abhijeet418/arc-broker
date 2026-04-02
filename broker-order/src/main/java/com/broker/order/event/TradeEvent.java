package com.broker.order.event;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.UUID;

/**
 * Published to "trade.events" topic when a webhook trade fill is received.
 * Consumed by broker-wallet (settlement) and broker-trade (persist).
 */
@Data
@Builder
public class TradeEvent {

    private UUID tradeId;
    private UUID brokerOrderId;
    private UUID userId;
    private String ticker;
    private String side;
    private long price;
    private long qty;
    private long lockedAmount;      // total locked on BUY orders, for wallet settlement
    private long filledCost;        // cumulative cost of all fills so far (price*qty summed)
    private long totalFilledQty;    // running total after this fill
    private long orderQty;          // original order qty
    private String orderStatus;     // PARTIALLY_FILLED or FILLED
    private Instant tradedAt;
}
