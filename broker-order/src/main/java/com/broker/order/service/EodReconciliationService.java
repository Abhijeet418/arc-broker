package com.broker.order.service;

import com.broker.order.client.WalletClient;
import com.broker.order.dto.WalletUnlockRequest;
import com.broker.order.model.BrokerOrder;
import com.broker.order.repository.BrokerOrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Runs at 15:35 IST (Mon-Fri) — 4 minutes after the exchange auto-cancels
 * all OPEN/PARTIALLY_FILLED orders at 15:31 IST.
 *
 * For each stale open order on broker side:
 *   1. Unlock wallet funds (BUY orders)
 *   2. Mark order as CANCELLED
 *   3. Publish order event via outbox → downstream notification
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EodReconciliationService {

    private final BrokerOrderRepository orderRepository;
    private final OrderPersistenceService persistenceService;
    private final WalletClient walletClient;

    @Scheduled(cron = "0 35 15 * * MON-FRI", zone = "Asia/Kolkata")
    public void reconcileEndOfDay() {
        List<BrokerOrder> openOrders = orderRepository.findByStatusIn(List.of("OPEN", "PARTIALLY_FILLED"));

        if (openOrders.isEmpty()) {
            log.info("EOD reconciliation: no open orders to reconcile");
            return;
        }

        log.info("EOD reconciliation: found {} open orders to cancel", openOrders.size());

        int success = 0;
        int failed = 0;

        for (BrokerOrder order : openOrders) {
            try {
                // Unlock remaining wallet funds for BUY orders
                // For partially filled orders, some lock was already released by fill settlements
                if ("BUY".equalsIgnoreCase(order.getSide()) && order.getLockedAmount() > 0) {
                    long remainingLock = Math.max(0, order.getLockedAmount() - order.getFilledCost());
                    if (remainingLock > 0) {
                        walletClient.unlockFunds(WalletUnlockRequest.builder()
                                .userId(order.getUserId())
                                .orderId(order.getBrokerOrderId())
                                .amount(remainingLock)
                                .description("EOD auto-cancel by exchange")
                                .build());
                    }
                }

                // Update order status + publish outbox event for notifications
                persistenceService.updateOrderStatus(order, "CANCELLED", "EOD_CANCELLED");
                success++;

            } catch (Exception e) {
                log.error("EOD reconciliation failed for order={} user={}: {}",
                        order.getBrokerOrderId(), order.getUserId(), e.getMessage(), e);
                failed++;
            }
        }

        log.info("EOD reconciliation complete: {} cancelled, {} failed", success, failed);
    }
}
