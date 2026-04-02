package com.broker.trade.event;

import lombok.Data;

import java.time.Instant;
import java.util.UUID;

/**
 * Matches the TradeEvent published by broker-order's outbox relay to "trade.events" topic.
 */
@Data
public class TradeEvent {

    private UUID tradeId;
    private UUID brokerOrderId;
    private UUID userId;
    private String ticker;
    private String side;
    private long price;
    private long qty;
    private long lockedAmount;
    private long totalFilledQty;
    private long orderQty;
    private String orderStatus;
    private Instant tradedAt;
}
