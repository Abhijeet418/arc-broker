package com.broker.marketdata.dto;

import lombok.Data;

/**
 * Matches the exchange's MarketDataEvent SSE payload.
 */
@Data
public class MarketDataEvent {

    private String type;     // "TRADE"
    private String ticker;
    private Long price;
    private Long qty;
    private Long ltp;
    private Long volume;
    private Long bestBid;
    private Long bestAsk;
}
