package com.broker.portfolio.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "processed_trades")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProcessedTrade {

    @Id
    @Column(name = "trade_id")
    private UUID tradeId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "processed_at", nullable = false)
    @Builder.Default
    private Instant processedAt = Instant.now();
}
