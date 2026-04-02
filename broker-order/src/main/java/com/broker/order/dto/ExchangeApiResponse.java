package com.broker.order.dto;

import lombok.Data;

/**
 * Generic wrapper matching the exchange's ApiResponse<T> structure.
 */
@Data
public class ExchangeApiResponse<T> {

    private boolean success;
    private T data;
    private String error;
    private String code;
    private String exchangeType;
}
