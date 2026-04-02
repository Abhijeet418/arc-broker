package com.broker.order.service;

import com.broker.order.client.ExchangeClient;
import com.broker.order.client.GttClient;
import com.broker.order.client.WalletClient;
import com.broker.order.config.BrokerConfig;
import com.broker.order.dto.*;
import com.broker.order.model.BrokerOrder;
import com.broker.order.repository.BrokerOrderRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderSagaOrchestrator {

    private final ExchangeClient exchangeClient;
    private final GttClient gttClient;
    private final WalletClient walletClient;
    private final BrokerOrderRepository orderRepository;
    private final OrderPersistenceService persistenceService;
    private final StringRedisTemplate redisTemplate;
    private final BrokerConfig brokerConfig;
    private final ObjectMapper objectMapper;

    private static final String LTP_KEY_PREFIX = "ltp:";

    // ──────────────── PLACE ORDER ────────────────

    /**
     * Place order saga:
     * 1. Validate price deviation (if applicable)
     * 2. Route STOP orders to GTT service (functionally equivalent)
     * 3. Calculate lock amount (BUY only)
     * 4. Lock wallet funds (BUY only)
     * 5. Submit to exchange
     *    ↳ on failure → unlock wallet (compensating)
     * 6. Save BrokerOrder + outbox in one DB transaction
     */
    public OrderResponse placeOrder(UUID userId, PlaceOrderRequest request) {
        // Pre-validate price deviation for LIMIT orders
        if ("LIMIT".equalsIgnoreCase(request.getOrderType()) && request.getPrice() != null) {
            validatePriceDeviation(request.getTicker(), request.getPrice());
        }

        // Legacy STOP support — redirect to GTT
        if ("STOP".equalsIgnoreCase(request.getOrderType())) {
            return delegateStopToGtt(userId, request);
        }

        OrderResponse response = placeImmediateOrder(userId, request, null);

        // If stop loss price is specified, create a GTT for the inverse side
        if (request.getStopLossPrice() != null && request.getStopLossPrice() > 0
                && response.getBrokerOrderId() != null) {
            boolean stopLossCreated = createStopLossGtt(userId, request, response.getBrokerOrderId());
            response.setStopLossActive(stopLossCreated);
            if (!stopLossCreated) {
                response.setWarning("Order placed but stop loss creation failed. Please create a GTT manually.");
            }
        }

        return response;
    }

    /**
     * Creates a GTT stop loss order after the main order is placed.
     * BUY order → SELL stop loss (triggers when LTP <= stopLossPrice)
     * SELL order → BUY stop loss (triggers when LTP >= stopLossPrice)
     * Returns true if the stop loss was successfully created, false otherwise.
     * Retries up to 2 times before giving up.
     */
    private boolean createStopLossGtt(UUID userId, PlaceOrderRequest request, UUID parentOrderId) {
        String inverseSide = "BUY".equalsIgnoreCase(request.getSide()) ? "SELL" : "BUY";
        int maxRetries = 3;
        for (int attempt = 1; attempt <= maxRetries; attempt++) {
            try {
                gttClient.createGtt(userId, request.getTicker(), inverseSide,
                        request.getStopLossPrice(), request.getQty(), parentOrderId);
                log.info("Stop loss GTT created: userId={} ticker={} side={} triggerPrice={} qty={} parentOrderId={}",
                        userId, request.getTicker(), inverseSide, request.getStopLossPrice(), request.getQty(), parentOrderId);
                return true;
            } catch (Exception e) {
                log.warn("Stop loss GTT creation attempt {}/{} failed: userId={} ticker={} error={}",
                        attempt, maxRetries, userId, request.getTicker(), e.getMessage());
                if (attempt < maxRetries) {
                    try {
                        Thread.sleep(100L * attempt);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        }
        log.error("FAILED to create stop loss GTT after {} retries: userId={} ticker={}",
                maxRetries, userId, request.getTicker());
        return false;
    }

    /**
     * STOP orders are handled by the GTT service.
     * We translate: STOP BUY → GTT(GTE, MARKET), STOP SELL → GTT(LTE, MARKET).
     */
    private OrderResponse delegateStopToGtt(UUID userId, PlaceOrderRequest request) {
        if (request.getTriggerPrice() == null || request.getTriggerPrice() <= 0) {
            throw new OrderRejectedException("STOP orders require a positive triggerPrice");
        }

        try {
            gttClient.createGtt(userId, request.getTicker(), request.getSide(),
                    request.getTriggerPrice(), request.getQty());
        } catch (GttClient.GttServiceException e) {
            throw new OrderRejectedException("Failed to create trigger order: " + e.getMessage());
        }

        // Return a synthetic response — the actual order lives in the GTT service
        return OrderResponse.builder()
                .brokerOrderId(null)
                .ticker(request.getTicker())
                .side(request.getSide().toUpperCase())
                .orderType("STOP")
                .triggerPrice(request.getTriggerPrice())
                .qty(request.getQty())
                .filledQty(0)
                .status("PENDING_TRIGGER")
                .build();
    }

    /**
     * Core order placement — sends immediately to exchange.
     * Used by both regular orders and triggered STOP orders.
     *
     * Ghost Order Fix: On timeout/network errors, queries exchange by clientOrderId
     * to determine if the order was actually placed before compensating.
     */
    private OrderResponse placeImmediateOrder(UUID userId, PlaceOrderRequest request, UUID parentOrderId) {
        UUID brokerOrderId = UUID.randomUUID();
        UUID clientOrderId = UUID.randomUUID();
        long lockedAmount = 0;

        // Calculate lock amount for BUY orders
        if ("BUY".equalsIgnoreCase(request.getSide())) {
            lockedAmount = calculateLockAmount(request);

            walletClient.lockFunds(WalletLockRequest.builder()
                    .userId(userId)
                    .orderId(brokerOrderId)
                    .amount(lockedAmount)
                    .description("BUY " + request.getQty() + " " + request.getTicker())
                    .build());
        }

        // Place on exchange
        ExchangeApiResponse<ExchangeOrderResponse> exchangeResponse;
        try {
            exchangeResponse = exchangeClient.placeOrder(
                    clientOrderId.toString(),
                    request.getTicker(),
                    request.getSide().toUpperCase(),
                    mapOrderType(request.getOrderType()),
                    request.getPrice(),
                    request.getQty(),
                    userId.toString()
            );
        } catch (ExchangeClient.ExchangeUnavailableException e) {
            // Exchange unreachable — the order _might_ have been placed.
            // Try to query the exchange to detect "ghost" orders.
            ExchangeApiResponse<ExchangeOrderResponse> recovered = tryRecoverByClientOrderId(clientOrderId);
            if (recovered != null && recovered.isSuccess() && recovered.getData() != null) {
                log.warn("Ghost order detected: exchange received order despite timeout. clientOrderId={}", clientOrderId);
                // Exchange DID process the order — persist it instead of compensating
                BrokerOrder order = persistenceService.persistOrder(brokerOrderId, userId, clientOrderId,
                        recovered.getData(), lockedAmount, request, parentOrderId);
                return toResponse(order);
            }
            // Exchange genuinely unreachable and order was NOT placed
            if (lockedAmount > 0) {
                compensateUnlockWithRetry(userId, brokerOrderId, lockedAmount, "Exchange offline");
            }
            throw new ExchangeOfflineException("Exchange is offline — the market may be closed");
        } catch (Exception e) {
            if (lockedAmount > 0) {
                compensateUnlockWithRetry(userId, brokerOrderId, lockedAmount, "Exchange rejected order");
            }
            throw new OrderRejectedException("Exchange rejected order: " + e.getMessage());
        }

        if (exchangeResponse == null || !exchangeResponse.isSuccess() || exchangeResponse.getData() == null) {
            if (lockedAmount > 0) {
                compensateUnlockWithRetry(userId, brokerOrderId, lockedAmount, "Exchange returned error");
            }
            String error = exchangeResponse != null ? exchangeResponse.getError() : "null response";
            throw new OrderRejectedException("Exchange error: " + error);
        }

        ExchangeOrderResponse exOrder = exchangeResponse.getData();

        // Market orders with no counterparty are auto-cancelled by the exchange engine.
        // If the exchange already says CANCELLED, save as CANCELLED and unlock funds.
        if ("CANCELLED".equalsIgnoreCase(exOrder.getStatus()) && lockedAmount > 0) {
            log.info("Exchange auto-cancelled market order (no liquidity): brokerOrderId={} ticker={}",
                    brokerOrderId, request.getTicker());
            compensateUnlockWithRetry(userId, brokerOrderId, lockedAmount, "Market order auto-cancelled (no liquidity)");
        }

        BrokerOrder order = persistenceService.persistOrder(brokerOrderId, userId, clientOrderId,
                exOrder, lockedAmount, request, parentOrderId);
        return toResponse(order);
    }

    // ──────────────── CANCEL ORDER ────────────────

    /**
     * Cancel order saga:
     * 1. Validate ownership
     * 2. Cancel on exchange
     * 3. Unlock wallet funds (BUY only, remaining amount)
     * 4. Update BrokerOrder + outbox in one DB transaction
     */
    public OrderResponse cancelOrder(UUID userId, UUID brokerOrderId) {
        BrokerOrder order = orderRepository.findByBrokerOrderIdAndUserId(brokerOrderId, userId)
                .orElseThrow(() -> new OrderNotFoundException("Order not found: " + brokerOrderId));

        if (!"OPEN".equals(order.getStatus()) && !"PARTIALLY_FILLED".equals(order.getStatus())) {
            throw new OrderRejectedException("Cannot cancel order in status: " + order.getStatus());
        }

        // Step 2: Cancel on exchange — use authoritative response
        ExchangeApiResponse<ExchangeOrderResponse> cancelResponse;
        try {
            cancelResponse = exchangeClient.cancelOrder(order.getExchangeOrderId());
        } catch (ExchangeClient.ExchangeUnavailableException e) {
            throw new ExchangeOfflineException("Exchange is offline — the market may be closed");
        } catch (Exception e) {
            // Exchange rejected the cancel — query exchange to sync actual status
            log.warn("Exchange rejected cancel for order={}: {}. Querying exchange for current status.",
                    brokerOrderId, e.getMessage());
            try {
                ExchangeApiResponse<ExchangeOrderResponse> statusResp =
                        exchangeClient.getOrder(order.getExchangeOrderId());
                if (statusResp != null && statusResp.isSuccess() && statusResp.getData() != null) {
                    String exStatus = statusResp.getData().getStatus();
                    if ("CANCELLED".equals(exStatus) || "FILLED".equals(exStatus)) {
                        // Exchange already cancelled/filled — sync broker state
                        order.setFilledQty(statusResp.getData().getFilledQty());
                        String newStatus = exStatus;
                        BrokerOrder updated = persistenceService.updateOrderStatus(order, newStatus, newStatus);
                        if ("BUY".equalsIgnoreCase(order.getSide()) && order.getLockedAmount() > 0
                                && "CANCELLED".equals(newStatus)) {
                            long remainingLock = Math.max(0, order.getLockedAmount() - order.getFilledCost());
                            if (remainingLock > 0) {
                                walletClient.unlockFunds(WalletUnlockRequest.builder()
                                        .userId(userId)
                                        .orderId(brokerOrderId)
                                        .amount(remainingLock)
                                        .description("Cancel order (synced) " + brokerOrderId)
                                        .build());
                            }
                        }
                        return toResponse(updated);
                    }
                }
            } catch (Exception queryEx) {
                log.warn("Failed to query exchange for order status: {}", queryEx.getMessage());
            }
            throw new OrderRejectedException("Cancel failed: Exchange cancel failed");
        }

        // Sync filledQty from exchange (handles partial-fill race)
        if (cancelResponse != null && cancelResponse.isSuccess() && cancelResponse.getData() != null) {
            order.setFilledQty(cancelResponse.getData().getFilledQty());
        }

        // Step 3: Unlock remaining locked funds for BUY orders
        // For partially filled orders, some lock was already released by fill settlements
        if ("BUY".equalsIgnoreCase(order.getSide()) && order.getLockedAmount() > 0) {
            long remainingLock = Math.max(0, order.getLockedAmount() - order.getFilledCost());
            if (remainingLock > 0) {
                walletClient.unlockFunds(WalletUnlockRequest.builder()
                        .userId(userId)
                        .orderId(brokerOrderId)
                        .amount(remainingLock)
                        .description("Cancel order " + brokerOrderId)
                        .build());
            }
        }

        // Step 4: Update locally
        BrokerOrder updated = persistenceService.updateOrderStatus(order, "CANCELLED", "CANCELLED");

        // Step 5: Cascade-cancel any stop-loss GTTs linked to this order
        try {
            gttClient.cancelByParentOrder(brokerOrderId);
        } catch (Exception e) {
            log.warn("Failed to cascade-cancel GTTs for order={}: {}", brokerOrderId, e.getMessage());
        }

        return toResponse(updated);
    }

    // ──────────────── MODIFY ORDER ────────────────

    /**
     * Modify order = cancel old + place new (with parentOrderId link).
     * Exchange doesn't support modify, so we do cancel-replace.
     *
     * Non-atomic modify fix: If the new order placement fails after cancel,
     * we record the failure clearly with status MODIFY_FAILED so the user knows
     * their position was lost. The cancelled order's details are preserved
     * for manual recovery or re-placement by the user.
     */
    public OrderResponse modifyOrder(UUID userId, UUID brokerOrderId, ModifyOrderRequest request) {
        BrokerOrder original = orderRepository.findByBrokerOrderIdAndUserId(brokerOrderId, userId)
                .orElseThrow(() -> new OrderNotFoundException("Order not found: " + brokerOrderId));

        if (!"OPEN".equals(original.getStatus())) {
            throw new OrderRejectedException("Can only modify OPEN orders, current status: " + original.getStatus());
        }

        // Cancel the original
        cancelOrder(userId, brokerOrderId);

        // Place new order with modifications
        PlaceOrderRequest newRequest = new PlaceOrderRequest();
        newRequest.setTicker(original.getTicker());
        newRequest.setSide(original.getSide());
        newRequest.setOrderType(original.getOrderType());
        newRequest.setPrice(request.getPrice() != null ? request.getPrice() : original.getPrice());
        newRequest.setQty(request.getQty() != null ? request.getQty() : original.getQty());

        // Attempt to place the replacement order
        try {
            return placeImmediateOrder(userId, newRequest, brokerOrderId);
        } catch (Exception e) {
            // CRITICAL: Cancel succeeded but new order failed.
            // Mark the original as MODIFY_FAILED so user is aware and can manually re-place.
            log.error("MODIFY FAILED: Original order {} was cancelled but replacement failed. " +
                    "User {} must re-place manually. Error: {}",
                    brokerOrderId, userId, e.getMessage());
            persistenceService.updateOrderStatus(original, "MODIFY_FAILED", "MODIFY_FAILED");
            throw new OrderRejectedException(
                    "Order was cancelled but replacement failed: " + e.getMessage() +
                    ". Original order marked as MODIFY_FAILED. Please place a new order.");
        }
    }

    // ──────────────── GET ORDERS ────────────────

    public OrderResponse getOrder(UUID userId, UUID brokerOrderId) {
        BrokerOrder order = orderRepository.findByBrokerOrderIdAndUserId(brokerOrderId, userId)
                .orElseThrow(() -> new OrderNotFoundException("Order not found: " + brokerOrderId));
        return toResponse(order);
    }

    public Page<OrderResponse> getUserOrders(UUID userId, List<String> statuses, String ticker, Pageable pageable) {
        Page<BrokerOrder> page;
        boolean hasStatuses = statuses != null && !statuses.isEmpty();
        boolean hasTicker = ticker != null && !ticker.isBlank();

        if (hasStatuses && hasTicker) {
            page = orderRepository.findByUserIdAndStatusInAndTickerOrderByCreatedAtDesc(
                    userId, statuses, ticker.toUpperCase(), pageable);
        } else if (hasStatuses) {
            page = orderRepository.findByUserIdAndStatusInOrderByCreatedAtDesc(userId, statuses, pageable);
        } else if (hasTicker) {
            page = orderRepository.findByUserIdAndTickerOrderByCreatedAtDesc(
                    userId, ticker.toUpperCase(), pageable);
        } else {
            page = orderRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable);
        }
        return page.map(this::toResponse);
    }

    // ──────────────── INTERNAL HELPERS ────────────────

    private long calculateLockAmount(PlaceOrderRequest request) {
        if ("LIMIT".equalsIgnoreCase(request.getOrderType())) {
            return Math.multiplyExact(request.getPrice(), request.getQty());
        }
        // MARKET order: lock LTP × qty × (1 + buffer%)
        Long ltp = getLtp(request.getTicker());
        if (ltp == null || ltp <= 0) {
            throw new OrderRejectedException("Cannot place MARKET BUY: no LTP available for " + request.getTicker());
        }
        int bufferPercent = brokerConfig.getMarketOrderBufferPercent();
        return Math.multiplyExact(Math.multiplyExact(ltp, request.getQty()), (100 + bufferPercent)) / 100;
    }

    /**
     * Pre-validate that the order price doesn't deviate >80% from session open price.
     * Exchange rejects these anyway — this gives a cleaner error.
     */
    private void validatePriceDeviation(String ticker, long price) {
        String openPriceStr = redisTemplate.opsForValue().get("session_open:" + ticker);
        if (openPriceStr == null) return; // can't validate without data — let exchange decide
        long openPrice = Long.parseLong(openPriceStr);
        if (openPrice <= 0) return;
        double deviation = Math.abs((double)(price - openPrice) / openPrice);
        if (deviation > 0.80) {
            throw new OrderRejectedException(
                    String.format("Price %d deviates %.0f%% from session open %d (max 80%%)",
                            price, deviation * 100, openPrice));
        }
    }

    /** Maps broker order type to exchange order type. STOP is placed as MARKET when triggered. */
    private String mapOrderType(String orderType) {
        if ("STOP".equalsIgnoreCase(orderType)) return "MARKET";
        return orderType.toUpperCase();
    }

    private Long getLtp(String ticker) {
        String value = redisTemplate.opsForValue().get(LTP_KEY_PREFIX + ticker);
        if (value == null) return null;
        return Long.parseLong(value);
    }

    private void compensateUnlockWithRetry(UUID userId, UUID brokerOrderId, long amount, String reason) {
        int maxRetries = 3;
        for (int attempt = 1; attempt <= maxRetries; attempt++) {
            try {
                walletClient.unlockFunds(WalletUnlockRequest.builder()
                        .userId(userId)
                        .orderId(brokerOrderId)
                        .amount(amount)
                        .description(reason)
                        .build());
                return;
            } catch (Exception e) {
                log.error("Compensating unlock attempt {}/{} failed for order={} amount={}: {}",
                        attempt, maxRetries, brokerOrderId, amount, e.getMessage());
                if (attempt == maxRetries) {
                    // Persist a record of the failed compensation for manual resolution
                    log.error("CRITICAL: All compensating unlock retries exhausted for order={} amount={}. " +
                            "Manual intervention required to unlock funds for user={}.",
                            brokerOrderId, amount, userId);
                    persistenceService.recordFailedCompensation(userId, brokerOrderId, amount, reason);
                } else {
                    try {
                        Thread.sleep(200L * attempt);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        }
    }

    /**
     * Attempt to recover from a timeout by querying the exchange for an order
     * that may have been placed but whose response was lost.
     * Returns null if the order cannot be found on the exchange.
     */
    private ExchangeApiResponse<ExchangeOrderResponse> tryRecoverByClientOrderId(UUID clientOrderId) {
        try {
            return exchangeClient.getOrderByClientId(clientOrderId.toString());
        } catch (Exception e) {
            log.warn("Failed to recover order by clientOrderId={}: {}", clientOrderId, e.getMessage());
            return null;
        }
    }

    private OrderResponse toResponse(BrokerOrder order) {
        return OrderResponse.builder()
                .brokerOrderId(order.getBrokerOrderId())
                .ticker(order.getTicker())
                .side(order.getSide())
                .orderType(order.getOrderType())
                .price(order.getPrice())
                .triggerPrice(order.getTriggerPrice())
                .qty(order.getQty())
                .filledQty(order.getFilledQty())
                .status(order.getStatus())
                .parentOrderId(order.getParentOrderId())
                .createdAt(order.getCreatedAt())
                .updatedAt(order.getUpdatedAt())
                .build();
    }

    // Custom exceptions
    public static class OrderRejectedException extends RuntimeException {
        public OrderRejectedException(String message) { super(message); }
    }

    public static class OrderNotFoundException extends RuntimeException {
        public OrderNotFoundException(String message) { super(message); }
    }

    public static class ExchangeOfflineException extends RuntimeException {
        public ExchangeOfflineException(String message) { super(message); }
    }
}
