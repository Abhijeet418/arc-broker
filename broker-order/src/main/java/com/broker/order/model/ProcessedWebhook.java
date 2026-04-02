package com.broker.order.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "processed_webhooks")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProcessedWebhook {

    @Id
    @Column(name = "trade_id")
    private UUID tradeId;

    @Column(name = "broker_order_id", nullable = false)
    private UUID brokerOrderId;

    @Column(name = "processed_at", nullable = false)
    @Builder.Default
    private Instant processedAt = Instant.now();
}
