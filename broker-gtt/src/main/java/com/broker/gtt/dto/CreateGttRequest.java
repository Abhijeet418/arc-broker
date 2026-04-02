package com.broker.gtt.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import lombok.Data;

@Data
public class CreateGttRequest {

    @NotBlank
    private String ticker;

    @Positive
    private long triggerPrice;

    @NotNull
    @Pattern(regexp = "GTE|LTE", message = "must be GTE or LTE")
    private String compareType;

    @NotNull
    @Pattern(regexp = "MARKET|LIMIT", message = "must be MARKET or LIMIT")
    private String orderType;

    @NotNull
    @Pattern(regexp = "BUY|SELL", message = "must be BUY or SELL")
    private String side;

    private Long limitPrice;

    @Positive
    private long qty;

    /** Optional: links this GTT to a parent broker order (for stop-loss cascade cancel) */
    private java.util.UUID parentOrderId;
}
