package com.broker.portfolio.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class AddTickersRequest {

    @NotEmpty(message = "At least one ticker is required")
    @Size(max = 50, message = "Maximum 50 tickers at once")
    private List<String> tickers;
}
