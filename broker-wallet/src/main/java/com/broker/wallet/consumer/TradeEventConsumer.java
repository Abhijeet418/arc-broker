package com.broker.wallet.consumer;

import com.broker.wallet.event.TradeEvent;
import com.broker.wallet.service.WalletService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class TradeEventConsumer {

    private final WalletService walletService;

    private static final int MAX_RETRIES = 5;
    private static final long RETRY_BASE_DELAY_MS = 50;

    @KafkaListener(topics = "trade.events", groupId = "wallet-service")
    public void onTradeEvent(TradeEvent event) {
        log.info("Received trade event: tradeId={}, orderId={}, side={}, price={}, qty={}",
                event.getTradeId(), event.getBrokerOrderId(), event.getSide(),
                event.getPrice(), event.getQty());

        // Idempotency: skip if this tradeId was already settled
        if (walletService.isTradeAlreadySettled(event.getTradeId())) {
            log.info("Duplicate trade event, skipping: tradeId={}", event.getTradeId());
            return;
        }

        for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
            try {
                settleEvent(event);
                return;
            } catch (ObjectOptimisticLockingFailureException e) {
                log.warn("Optimistic lock conflict on wallet settlement (attempt {}/{}): tradeId={}",
                        attempt, MAX_RETRIES, event.getTradeId());
                if (attempt == MAX_RETRIES) {
                    log.error("CRITICAL: Exhausted retries for wallet settlement: tradeId={} orderId={}",
                            event.getTradeId(), event.getBrokerOrderId(), e);
                    throw e; // let Kafka redeliver
                }
                try {
                    Thread.sleep(RETRY_BASE_DELAY_MS * attempt);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new RuntimeException("Interrupted during retry", ie);
                }
            } catch (DataIntegrityViolationException e) {
                // Idempotency constraint caught duplicate — safe to skip
                log.info("Trade already settled (constraint): tradeId={}", event.getTradeId());
                return;
            } catch (Exception e) {
                log.error("Failed to process trade event for orderId={}: {}",
                        event.getBrokerOrderId(), e.getMessage(), e);
                throw e; // let Kafka redeliver
            }
        }
    }

    private void settleEvent(TradeEvent event) {
        if ("BUY".equals(event.getSide())) {
            long actualCost = Math.multiplyExact(event.getPrice(), event.getQty());
            long effectiveFilledQty = event.getEffectiveFilledQty();
            long lockedToRelease;
            if (effectiveFilledQty >= event.getOrderQty()) {
                // Fully filled — release ALL remaining lock
                // Previous fills each released their actualCost, so remaining = lock - (totalCost - thisCost)
                long previouslyReleased = event.getFilledCost() - actualCost;
                lockedToRelease = Math.max(0, event.getLockedAmount() - previouslyReleased);
            } else {
                // Partially filled — release only the cost of this fill
                lockedToRelease = actualCost;
            }
            walletService.settleBuyFill(
                    event.getUserId(), event.getBrokerOrderId(), actualCost, lockedToRelease,
                    event.getTradeId());

        } else if ("SELL".equals(event.getSide())) {
            long proceeds = Math.multiplyExact(event.getPrice(), event.getQty());
            walletService.settleSellFill(
                    event.getUserId(), event.getBrokerOrderId(), proceeds,
                    event.getTradeId());
        }
    }
}
