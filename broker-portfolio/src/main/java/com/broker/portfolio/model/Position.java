package com.broker.portfolio.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "positions", uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "ticker"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Position {

    @Id
    @Column(name = "position_id")
    private UUID positionId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false, length = 20)
    private String ticker;

    @Column(nullable = false)
    @Builder.Default
    private long qty = 0;

    @Column(name = "avg_buy_price", nullable = false)
    @Builder.Default
    private long avgBuyPrice = 0;

    @Column(name = "realized_pnl", nullable = false)
    @Builder.Default
    private long realizedPnl = 0;

    @Version
    @Column(nullable = false)
    @Builder.Default
    private long version = 0;

    @Column(name = "updated_at", nullable = false)
    @Builder.Default
    private Instant updatedAt = Instant.now();
}
