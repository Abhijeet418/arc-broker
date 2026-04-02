package com.broker.gtt.model.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "gtt_orders")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GttOrder {

    @Id
    @Column(name = "gtt_id")
    private UUID gttId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false, length = 20)
    private String ticker;

    @Column(name = "trigger_price", nullable = false)
    private long triggerPrice;

    @Column(name = "compare_type", nullable = false, length = 3)
    private String compareType;

    @Column(name = "order_type", nullable = false, length = 10)
    private String orderType;

    @Column(nullable = false, length = 4)
    private String side;

    @Column(name = "limit_price")
    private Long limitPrice;

    @Column(nullable = false)
    private long qty;

    @Column(name = "locked_amount", nullable = false)
    @Builder.Default
    private long lockedAmount = 0;

    @Column(nullable = false, length = 20)
    @Builder.Default
    private String status = "PENDING";

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    @Builder.Default
    private Instant updatedAt = Instant.now();

    @Column(name = "triggered_at")
    private Instant triggeredAt;

    @Column(name = "parent_order_id")
    private UUID parentOrderId;
}
