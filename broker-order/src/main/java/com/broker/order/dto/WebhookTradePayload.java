package com.broker.order.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.time.Instant;
import java.util.UUID;

/**
 * Payload POSTed by the exchange webhook on trade fills.
 */
@Data
public class WebhookTradePayload {

    @NotNull
    private UUID tradeId;
    @NotBlank
    private String ticker;
    @Positive
    private long price;
    @Positive
    private long qty;
    @NotNull
    private UUID orderId;   // exchange order ID
    @NotBlank
    private String side;
    @NotNull
    private Instant tradedAt;
}
