package com.broker.portfolio.dto;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Data
@Builder
public class WatchlistDetailResponse {

    private UUID watchlistId;
    private String name;
    private List<TickerEntry> tickers;
    private Instant createdAt;

    @Data
    @Builder
    public static class TickerEntry {
        private String ticker;
        private Long ltp;
        private Instant addedAt;
    }
}
