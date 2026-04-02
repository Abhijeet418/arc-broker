package com.broker.marketdata.dto;

import lombok.Data;

import java.util.List;

/**
 * Matches exchange's ApiResponse<List<TickerResponse>> for GET /tickers.
 */
@Data
public class ExchangeTickersResponse {

    private boolean success;
    private List<TickerInfo> data;
    private String error;

    @Data
    public static class TickerInfo {
        private String symbol;
        private String name;
        private String status;
        private long lotSize;
        private Long sessionOpenPrice;
        private String exchangeType;
    }
}
