package com.broker.portfolio.dto;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
public class WatchlistResponse {

    private UUID watchlistId;
    private String name;
    private int tickerCount;
    private Instant createdAt;
}
