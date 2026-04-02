package com.broker.trade.dto;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
public class TradeResponse {

    private UUID tradeId;
    private UUID brokerOrderId;
    private String ticker;
    private String side;
    private long price;
    private long qty;
    private Instant tradedAt;
}
