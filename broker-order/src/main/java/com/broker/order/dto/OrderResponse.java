package com.broker.order.dto;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
public class OrderResponse {

    private UUID brokerOrderId;
    private String ticker;
    private String side;
    private String orderType;
    private Long price;
    private Long triggerPrice;
    private long qty;
    private long filledQty;
    private String status;
    private UUID parentOrderId;
    private Instant createdAt;
    private Instant updatedAt;
    private Boolean stopLossActive;
    private String warning;
}
