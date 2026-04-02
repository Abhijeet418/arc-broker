package com.broker.wallet.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

/**
 * Published to Kafka topic: wallet.events
 * Consumed by: broker-notification
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WalletEvent {

    private String type;        // LOCKED, UNLOCKED, CREDITED, DEBITED, TOPUP
    private UUID userId;
    private long amount;
    private long balanceAfter;
    private UUID referenceId;   // orderId or tradeId
    private String description;
    private Instant timestamp;
}
