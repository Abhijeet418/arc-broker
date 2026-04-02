package com.broker.wallet.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WalletResponse {

    private UUID userId;
    private long totalBalance;
    private long lockedBalance;
    private long availableBalance;
    private Instant updatedAt;
}
