package com.broker.gtt.dto;

import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class LtpEvent {

    private String ticker;
    private long ltp;
    private Long bestBid;
    private Long bestAsk;
    private Long volume;
    private long timestamp;
}
