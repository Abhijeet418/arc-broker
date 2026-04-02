package com.broker.wallet.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "broker_losses")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BrokerLoss {

    @Id
    @Column(name = "loss_id")
    private UUID lossId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "order_id")
    private UUID orderId;

    @Column(name = "trade_id", nullable = false)
    private UUID tradeId;

    @Column(nullable = false)
    private long expected;

    @Column(nullable = false)
    private long charged;

    @Column(nullable = false)
    private long deficit;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();
}
