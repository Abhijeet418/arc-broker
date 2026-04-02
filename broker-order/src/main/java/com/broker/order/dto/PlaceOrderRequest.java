package com.broker.order.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import lombok.Data;

@Data
public class PlaceOrderRequest {

    @NotBlank
    private String ticker;

    @NotNull
    @Pattern(regexp = "BUY|SELL", message = "side must be BUY or SELL")
    private String side;

    @NotNull
    @Pattern(regexp = "MARKET|LIMIT|STOP", message = "orderType must be MARKET, LIMIT, or STOP")
    private String orderType;

    @Positive(message = "price must be positive")
    private Long price;        // required for LIMIT, null for MARKET (in paise)

    private Long triggerPrice; // deprecated — use stopLossPrice instead

    private Long stopLossPrice; // optional: creates a GTT stop loss order at this price (in paise)

    @Positive
    private long qty;
}
