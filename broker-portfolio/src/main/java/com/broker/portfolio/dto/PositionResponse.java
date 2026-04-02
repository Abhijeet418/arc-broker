package com.broker.portfolio.dto;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class PositionResponse {

    private String ticker;
    private long qty;
    private long avgBuyPrice;     // in paise
    private long investedValue;   // avgBuyPrice * qty
    private long currentValue;    // ltp * qty (0 if LTP unavailable)
    private long unrealizedPnl;   // currentValue - investedValue
    private long realizedPnl;     // cumulative from sells
}
