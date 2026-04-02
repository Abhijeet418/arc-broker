package com.broker.order.event;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.UUID;

/**
 * Published to "order.events" topic whenever an order changes state.
 */
@Data
@Builder
public class OrderEvent {

    private String eventType;  // PLACED, CANCELLED, MODIFIED, PARTIALLY_FILLED, FILLED, REJECTED
    private UUID brokerOrderId;
    private UUID userId;
    private String ticker;
    private String side;
    private String orderType;
    private Long price;
    private long qty;
    private long filledQty;
    private long lockedAmount;
    private String status;
    private Instant timestamp;
}
