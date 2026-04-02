package com.broker.wallet.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.util.UUID;

/**
 * Internal request from broker-order: release locked funds (cancel/reject).
 */
@Data
public class UnlockFundsRequest {

    @NotNull
    private UUID userId;

    @NotNull
    private UUID orderId;

    @Positive
    private long amount;

    private String description;
}
