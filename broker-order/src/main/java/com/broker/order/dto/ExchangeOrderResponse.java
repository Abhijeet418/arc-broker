package com.broker.order.dto;

import lombok.Data;

import java.time.Instant;
import java.util.UUID;

/**
 * Maps the exchange's ApiResponse<OrderResponse> payload.
 */
@Data
public class ExchangeOrderResponse {

    private UUID orderId;
    private String clientOrderId;
    private String ticker;
    private String side;
    private String orderType;
    private Long price;
    private long qty;
    private long filledQty;
    private String status;
    private Long sequenceNumber;
    private Instant createdAt;
}
