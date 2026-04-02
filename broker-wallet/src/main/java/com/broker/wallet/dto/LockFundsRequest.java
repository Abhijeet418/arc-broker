package com.broker.wallet.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.util.UUID;

/**
 * Internal request from broker-order (saga step 1): lock funds before placing order.
 */
@Data
public class LockFundsRequest {

    @NotNull
    private UUID userId;

    @NotNull
    private UUID orderId;

    @Positive
    private long amount;

    private String description;
}
