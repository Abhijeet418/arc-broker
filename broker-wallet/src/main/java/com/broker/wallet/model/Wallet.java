package com.broker.wallet.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "wallets")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Wallet {

    @Id
    @Column(name = "wallet_id")
    private UUID walletId;

    @Column(name = "user_id", nullable = false, unique = true)
    private UUID userId;

    @Column(name = "total_balance", nullable = false)
    @Builder.Default
    private long totalBalance = 0;

    @Column(name = "locked_balance", nullable = false)
    @Builder.Default
    private long lockedBalance = 0;

    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "updated_at", nullable = false)
    @Builder.Default
    private Instant updatedAt = Instant.now();

    public long getAvailableBalance() {
        return totalBalance - lockedBalance;
    }
}
