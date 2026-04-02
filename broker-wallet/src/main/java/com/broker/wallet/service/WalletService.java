package com.broker.wallet.service;

import com.broker.wallet.dto.*;
import com.broker.wallet.event.WalletEvent;
import com.broker.wallet.model.BrokerLoss;
import com.broker.wallet.model.ProcessedTrade;
import com.broker.wallet.model.Wallet;
import com.broker.wallet.model.WalletTransaction;
import com.broker.wallet.repository.BrokerLossRepository;
import com.broker.wallet.repository.ProcessedTradeRepository;
import com.broker.wallet.repository.WalletRepository;
import com.broker.wallet.repository.WalletTransactionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class WalletService {

    private final WalletRepository walletRepository;
    private final WalletTransactionRepository txnRepository;
    private final ProcessedTradeRepository processedTradeRepository;
    private final BrokerLossRepository brokerLossRepository;
    private final KafkaTemplate<String, Object> kafkaTemplate;

    @Value("${broker.wallet.starting-balance-paise}")
    private long startingBalance;

    @Value("${broker.wallet.max-balance-paise}")
    private long maxBalance;

    @Value("${broker.wallet.max-topup-per-day-paise}")
    private long maxTopupPerDay;

    @Value("${broker.wallet.max-topup-per-request-paise}")
    private long maxTopupPerRequest;

    // ─── Wallet creation (called by auth service on register) ───

    @Transactional
    public WalletResponse createWallet(UUID userId) {
        if (walletRepository.findByUserId(userId).isPresent()) {
            throw new IllegalArgumentException("Wallet already exists for user");
        }

        Wallet wallet = Wallet.builder()
                .walletId(UUID.randomUUID())
                .userId(userId)
                .totalBalance(startingBalance)
                .build();
        wallet.setUpdatedAt(Instant.now());
        walletRepository.save(wallet);

        recordTransaction(wallet, "TOPUP", startingBalance, null, "Welcome bonus");
        publishEvent("TOPUP", wallet, startingBalance, null, "Welcome bonus");

        return toResponse(wallet);
    }

    // ─── User-facing: get balance ───

    @Transactional(readOnly = true)
    public WalletResponse getWallet(UUID userId) {
        Wallet wallet = findWalletByUserId(userId);
        return toResponse(wallet);
    }

    // ─── User-facing: transaction history ───

    @Transactional(readOnly = true)
    public Page<WalletTransactionResponse> getTransactions(UUID userId, Pageable pageable) {
        Wallet wallet = findWalletByUserId(userId);
        return txnRepository.findByWalletIdOrderByCreatedAtDesc(wallet.getWalletId(), pageable)
                .map(this::toTxnResponse);
    }

    // ─── User-facing: top-up ───

    @Transactional
    public WalletResponse topUp(UUID userId, long amount) {
        if (amount <= 0) {
            throw new IllegalArgumentException("Top-up amount must be positive");
        }
        if (amount > maxTopupPerRequest) {
            throw new IllegalArgumentException("Max top-up per request is ₹" + maxTopupPerRequest / 100);
        }

        Wallet wallet = findWalletByUserId(userId);

        // Check daily cap
        Instant startOfDay = LocalDate.now(ZoneId.of("Asia/Kolkata"))
                .atStartOfDay(ZoneId.of("Asia/Kolkata")).toInstant();
        long todayTopups = txnRepository.sumTopupsSince(wallet.getWalletId(), startOfDay);
        if (Math.addExact(todayTopups, amount) > maxTopupPerDay) {
            throw new IllegalArgumentException("Daily top-up limit reached (₹" + maxTopupPerDay / 100 + "/day)");
        }

        // Check max balance
        long newBalance = Math.addExact(wallet.getTotalBalance(), amount);
        if (newBalance > maxBalance) {
            throw new IllegalArgumentException("Balance cannot exceed ₹" + maxBalance / 100);
        }

        wallet.setTotalBalance(newBalance);
        wallet.setUpdatedAt(Instant.now());
        walletRepository.save(wallet);

        recordTransaction(wallet, "TOPUP", amount, null, "Top-up");
        publishEvent("TOPUP", wallet, amount, null, "Top-up");

        return toResponse(wallet);
    }

    // ─── User-facing: withdraw ───

    @Transactional
    public WalletResponse withdraw(UUID userId, long amount) {
        if (amount <= 0) {
            throw new IllegalArgumentException("Withdrawal amount must be positive");
        }

        Wallet wallet = findWalletByUserId(userId);

        if (wallet.getAvailableBalance() < amount) {
            throw new IllegalArgumentException("Insufficient available balance. Available: ₹" +
                    wallet.getAvailableBalance() / 100 + ", Requested: ₹" + amount / 100);
        }

        wallet.setTotalBalance(wallet.getTotalBalance() - amount);
        wallet.setUpdatedAt(Instant.now());
        walletRepository.save(wallet);

        recordTransaction(wallet, "WITHDRAWAL", amount, null, "Withdrawal");
        publishEvent("WITHDRAWAL", wallet, amount, null, "Withdrawal");

        return toResponse(wallet);
    }

    // ─── Internal: lock funds (called by order service saga) ───

    @Transactional
    public WalletResponse lockFunds(LockFundsRequest request) {
        Wallet wallet = findWalletByUserId(request.getUserId());

        if (wallet.getAvailableBalance() < request.getAmount()) {
            throw new IllegalArgumentException("Insufficient funds. Available: ₹" +
                    wallet.getAvailableBalance() / 100 + ", Required: ₹" + request.getAmount() / 100);
        }

        wallet.setLockedBalance(Math.addExact(wallet.getLockedBalance(), request.getAmount()));
        wallet.setUpdatedAt(Instant.now());
        walletRepository.save(wallet);

        recordTransaction(wallet, "LOCK", request.getAmount(), request.getOrderId(),
                request.getDescription() != null ? request.getDescription() : "Funds locked for order");
        publishEvent("LOCKED", wallet, request.getAmount(), request.getOrderId(), "Funds locked for order");

        return toResponse(wallet);
    }

    // ─── Internal: unlock funds (cancel/reject compensating tx) ───

    @Transactional
    public WalletResponse unlockFunds(UnlockFundsRequest request) {
        Wallet wallet = findWalletByUserId(request.getUserId());

        long newLocked = wallet.getLockedBalance() - request.getAmount();
        if (newLocked < 0) {
            log.warn("Unlock amount {} exceeds locked balance {} for user {}. Clamping to 0.",
                    request.getAmount(), wallet.getLockedBalance(), request.getUserId());
            newLocked = 0;
        }

        wallet.setLockedBalance(newLocked);
        wallet.setUpdatedAt(Instant.now());
        walletRepository.save(wallet);

        recordTransaction(wallet, "UNLOCK", request.getAmount(), request.getOrderId(),
                request.getDescription() != null ? request.getDescription() : "Funds unlocked");
        publishEvent("UNLOCKED", wallet, request.getAmount(), request.getOrderId(), "Funds unlocked");

        return toResponse(wallet);
    }

    // ─── Internal: settle a BUY fill (deduct actual cost from total, release lock) ───

    @Transactional
    public void settleBuyFill(UUID userId, UUID orderId, long actualCost, long lockedForOrder, UUID tradeId) {
        Wallet wallet = findWalletByUserId(userId);

        // Guard: if actual cost exceeds total balance (e.g., market order flash spike),
        // cap the deduction. Never allow balance to go negative.
        long effectiveCost = actualCost;
        if (effectiveCost > wallet.getTotalBalance()) {
            long deficit = effectiveCost - wallet.getTotalBalance();
            log.warn("Buy settlement cost {} exceeds total balance {} for user={} orderId={}. " +
                    "Capping to available balance. Broker absorbs deficit of {}.",
                    actualCost, wallet.getTotalBalance(), userId, orderId, deficit);
            effectiveCost = wallet.getTotalBalance();

            brokerLossRepository.save(BrokerLoss.builder()
                    .lossId(UUID.randomUUID())
                    .userId(userId)
                    .orderId(orderId)
                    .tradeId(tradeId)
                    .expected(actualCost)
                    .charged(effectiveCost)
                    .deficit(deficit)
                    .build());
        }

        // Deduct actual cost from total
        wallet.setTotalBalance(wallet.getTotalBalance() - effectiveCost);
        // Release locked amount for this order
        long newLocked = wallet.getLockedBalance() - lockedForOrder;
        wallet.setLockedBalance(Math.max(newLocked, 0));
        wallet.setUpdatedAt(Instant.now());
        walletRepository.save(wallet);

        recordTransaction(wallet, "DEBIT", actualCost, orderId, "Buy fill settled [trade:" + tradeId + "]");
        if (lockedForOrder > actualCost) {
            long overLock = lockedForOrder - actualCost;
            recordTransaction(wallet, "UNLOCK", overLock, orderId, "Over-lock released");
        }
        publishEvent("DEBITED", wallet, actualCost, orderId, "Buy fill settled");

        markTradeProcessed(tradeId, userId);
    }

    // ─── Internal: settle a SELL fill (credit proceeds) ───

    @Transactional
    public void settleSellFill(UUID userId, UUID orderId, long proceeds, UUID tradeId) {
        Wallet wallet = findWalletByUserId(userId);

        long newBalance = Math.addExact(wallet.getTotalBalance(), proceeds);
        wallet.setTotalBalance(newBalance);
        wallet.setUpdatedAt(Instant.now());
        walletRepository.save(wallet);

        recordTransaction(wallet, "CREDIT", proceeds, orderId, "Sell proceeds credited [trade:" + tradeId + "]");
        publishEvent("CREDITED", wallet, proceeds, orderId, "Sell proceeds credited");

        markTradeProcessed(tradeId, userId);
    }

    // ─── Internal: check if a tradeId has already been settled (idempotency) ───

    @Transactional(readOnly = true)
    public boolean isTradeAlreadySettled(UUID tradeId) {
        return processedTradeRepository.existsByTradeId(tradeId);
    }

    private void markTradeProcessed(UUID tradeId, UUID userId) {
        processedTradeRepository.save(ProcessedTrade.builder()
                .tradeId(tradeId)
                .userId(userId)
                .build());
    }

    // ─── Helpers ───

    private Wallet findWalletByUserId(UUID userId) {
        return walletRepository.findByUserId(userId)
                .orElseThrow(() -> new IllegalArgumentException("Wallet not found for user"));
    }

    private void recordTransaction(Wallet wallet, String type, long amount, UUID referenceId, String description) {
        WalletTransaction txn = WalletTransaction.builder()
                .txnId(UUID.randomUUID())
                .walletId(wallet.getWalletId())
                .type(type)
                .amount(amount)
                .balanceAfter(wallet.getTotalBalance())
                .referenceId(referenceId)
                .description(description)
                .build();
        txnRepository.save(txn);
    }

    private void publishEvent(String type, Wallet wallet, long amount, UUID referenceId, String description) {
        WalletEvent event = WalletEvent.builder()
                .type(type)
                .userId(wallet.getUserId())
                .amount(amount)
                .balanceAfter(wallet.getTotalBalance())
                .referenceId(referenceId)
                .description(description)
                .timestamp(Instant.now())
                .build();
        kafkaTemplate.send("wallet.events", wallet.getUserId().toString(), event);
    }

    private WalletResponse toResponse(Wallet wallet) {
        return WalletResponse.builder()
                .userId(wallet.getUserId())
                .totalBalance(wallet.getTotalBalance())
                .lockedBalance(wallet.getLockedBalance())
                .availableBalance(wallet.getAvailableBalance())
                .updatedAt(wallet.getUpdatedAt())
                .build();
    }

    private WalletTransactionResponse toTxnResponse(WalletTransaction txn) {
        return WalletTransactionResponse.builder()
                .txnId(txn.getTxnId())
                .type(txn.getType())
                .amount(txn.getAmount())
                .balanceAfter(txn.getBalanceAfter())
                .referenceId(txn.getReferenceId())
                .description(txn.getDescription())
                .createdAt(txn.getCreatedAt())
                .build();
    }
}
