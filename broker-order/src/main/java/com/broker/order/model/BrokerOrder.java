package com.broker.order.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "broker_orders")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BrokerOrder {

    @Id
    @Column(name = "broker_order_id")
    private UUID brokerOrderId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "exchange_order_id")
    private UUID exchangeOrderId;

    @Column(name = "client_order_id", nullable = false, unique = true)
    private UUID clientOrderId;

    @Column(nullable = false, length = 20)
    private String ticker;

    @Column(nullable = false, length = 4)
    private String side;

    @Column(name = "order_type", nullable = false, length = 10)
    private String orderType;

    private Long price;

    @Column(name = "trigger_price")
    private Long triggerPrice;

    @Column(nullable = false)
    private long qty;

    @Column(name = "filled_qty", nullable = false)
    @Builder.Default
    private long filledQty = 0;

    @Column(name = "locked_amount", nullable = false)
    @Builder.Default
    private long lockedAmount = 0;

    @Column(name = "filled_cost", nullable = false)
    @Builder.Default
    private long filledCost = 0;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "parent_order_id")
    private UUID parentOrderId;

    @Version
    @Column(nullable = false)
    @Builder.Default
    private long version = 0;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    @Builder.Default
    private Instant updatedAt = Instant.now();
}
