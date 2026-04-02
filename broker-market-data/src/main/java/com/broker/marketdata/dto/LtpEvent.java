package com.broker.marketdata.dto;

import lombok.Builder;
import lombok.Data;

/**
 * Published to Kafka "ltp.events" topic and broadcast over WebSocket.
 */
@Data
@Builder
public class LtpEvent {

    private String ticker;
    private long ltp;
    private Long bestBid;
    private Long bestAsk;
    private Long volume;
    private long timestamp;  // epoch millis
}
