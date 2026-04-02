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
public class WalletTransactionResponse {

    private UUID txnId;
    private String type;
    private long amount;
    private long balanceAfter;
    private UUID referenceId;
    private String description;
    private Instant createdAt;
}
