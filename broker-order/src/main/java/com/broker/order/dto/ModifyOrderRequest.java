package com.broker.order.dto;

import jakarta.validation.constraints.Positive;
import lombok.Data;

@Data
public class ModifyOrderRequest {

    private Long price;   // new price in paise (null = keep same)

    @Positive
    private Long qty;     // new qty (null = keep same)
}
