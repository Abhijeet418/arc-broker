package com.broker.gtt.dto;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
public class GttResponse {

    private UUID gttId;
    private String ticker;
    private long triggerPrice;
    private String compareType;
    private String orderType;
    private String side;
    private Long limitPrice;
    private long qty;
    private long lockedAmount;
    private String status;
    private Instant createdAt;
    private Instant triggeredAt;
    private UUID parentOrderId;
}
