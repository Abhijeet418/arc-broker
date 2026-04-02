package com.broker.portfolio.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class WatchlistItemId implements Serializable {
    private UUID watchlistId;
    private String ticker;
}
