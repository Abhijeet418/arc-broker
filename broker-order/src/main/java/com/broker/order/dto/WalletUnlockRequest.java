package com.broker.order.dto;

import lombok.Builder;
import lombok.Data;

import java.util.UUID;

/**
 * Sent to broker-wallet's internal unlock endpoint.
 */
@Data
@Builder
public class WalletUnlockRequest {

    private UUID userId;
    private UUID orderId;      // brokerOrderId
    private long amount;       // in paise
    private String description;
}
