package com.broker.portfolio.dto;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class PortfolioSummaryResponse {

    private long totalInvestedValue;
    private long totalCurrentValue;
    private long totalUnrealizedPnl;
    private long totalRealizedPnl;
    private List<PositionResponse> positions;
}
