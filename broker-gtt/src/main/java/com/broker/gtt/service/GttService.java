package com.broker.gtt.service;

import com.broker.gtt.client.WalletClient;
import com.broker.gtt.dto.CreateGttRequest;
import com.broker.gtt.dto.GttResponse;
import com.broker.gtt.engine.GttTriggerEngine;
import com.broker.gtt.model.entity.GttOrder;
import com.broker.gtt.repository.GttOrderRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

@Slf4j
@Service
public class GttService {

    private final GttOrderRepository gttOrderRepository;
    private final WalletClient walletClient;
    private final GttTriggerEngine triggerEngine;
    private final TransactionTemplate transactionTemplate;

    public GttService(GttOrderRepository gttOrderRepository, WalletClient walletClient,
                      GttTriggerEngine triggerEngine, TransactionTemplate transactionTemplate) {
        this.gttOrderRepository = gttOrderRepository;
        this.walletClient = walletClient;
        this.triggerEngine = triggerEngine;
        this.transactionTemplate = transactionTemplate;
    }

    /**
     * Create: 1) Lock wallet (HTTP, committed on wallet side), 2) Save GTT in DB.
     * If GTT save fails, compensate by unlocking wallet.
     */
    public GttResponse createGtt(UUID userId, CreateGttRequest request) {
        if ("LIMIT".equals(request.getOrderType()) && request.getLimitPrice() == null) {
            throw new GttValidationException("limitPrice is required for LIMIT order type");
        }

        UUID gttId = UUID.randomUUID();
        long lockedAmount = 0;

        // Step 1: Lock wallet funds upfront for BUY GTTs (HTTP — committed on wallet service)
        if ("BUY".equals(request.getSide())) {
            lockedAmount = calculateLockAmount(request);
            walletClient.lockFunds(userId, gttId, lockedAmount,
                    "GTT BUY lock — " + request.getTicker() + " trigger@" + request.getTriggerPrice());
        }

        // Step 2: Save GTT in local DB
        final long finalLockedAmount = lockedAmount;
        GttOrder gtt;
        try {
            gtt = transactionTemplate.execute(status -> {
                GttOrder order = GttOrder.builder()
                        .gttId(gttId)
                        .userId(userId)
                        .ticker(request.getTicker())
                        .triggerPrice(request.getTriggerPrice())
                        .compareType(request.getCompareType())
                        .orderType(request.getOrderType())
                        .side(request.getSide())
                        .limitPrice(request.getLimitPrice())
                        .qty(request.getQty())
                        .lockedAmount(finalLockedAmount)
                        .parentOrderId(request.getParentOrderId())
                        .build();
                return gttOrderRepository.save(order);
            });
        } catch (Exception e) {
            // Compensate: unlock wallet since GTT save failed
            if ("BUY".equals(request.getSide()) && finalLockedAmount > 0) {
                log.warn("GTT save failed, compensating wallet unlock for gttId={}", gttId, e);
                try {
                    walletClient.unlockFunds(userId, gttId, finalLockedAmount,
                            "GTT creation failed — releasing lock");
                } catch (Exception ex) {
                    log.error("CRITICAL: Failed to compensate wallet unlock for failed GTT creation gttId={}", gttId, ex);
                }
            }
            throw e;
        }

        triggerEngine.addToCache(gtt);
        log.info("GTT created: gttId={} userId={} ticker={} side={} triggerPrice={}",
                gttId, userId, request.getTicker(), request.getSide(), request.getTriggerPrice());

        return toResponse(gtt);
    }

    /**
     * Cancel: 1) Mark GTT as CANCELLED in DB (committed), 2) Unlock wallet.
     * If wallet unlock fails, the funds stay locked (need manual/scheduled cleanup)
     * but GTT is safely cancelled and won't trigger.
     */
    public GttResponse cancelGtt(UUID userId, UUID gttId) {
        GttOrder gtt = transactionTemplate.execute(status -> {
            GttOrder order = gttOrderRepository.findByGttIdAndUserId(gttId, userId)
                    .orElseThrow(() -> new GttNotFoundException("GTT order not found: " + gttId));

            if (!"PENDING".equals(order.getStatus())) {
                throw new GttValidationException("Only PENDING GTT orders can be cancelled");
            }

            order.setStatus("CANCELLED");
            return gttOrderRepository.save(order);
        });

        // Step 2: Unlock wallet (HTTP — GTT is already cancelled in DB, safe even if this fails)
        if ("BUY".equals(gtt.getSide()) && gtt.getLockedAmount() > 0) {
            try {
                walletClient.unlockFunds(userId, gttId, gtt.getLockedAmount(),
                        "GTT cancelled — " + gtt.getTicker());
            } catch (Exception e) {
                log.error("Failed to unlock wallet after GTT cancellation gttId={} amount={} — requires manual cleanup",
                        gttId, gtt.getLockedAmount(), e);
            }
        }

        triggerEngine.removeFromCache(gttId, gtt.getTicker());
        log.info("GTT cancelled: gttId={} userId={}", gttId, userId);
        return toResponse(gtt);
    }

    /**
     * Cancel all PENDING GTT orders linked to a parent broker order.
     * Used for cascade cancel when the parent order is cancelled.
     */
    public int cancelByParentOrder(UUID parentOrderId) {
        List<GttOrder> linked = gttOrderRepository.findByParentOrderIdAndStatus(parentOrderId, "PENDING");
        int cancelled = 0;
        for (GttOrder gtt : linked) {
            try {
                transactionTemplate.executeWithoutResult(status -> {
                    gtt.setStatus("CANCELLED");
                    gtt.setUpdatedAt(java.time.Instant.now());
                    gttOrderRepository.save(gtt);
                });
                // Best-effort unlock
                if ("BUY".equals(gtt.getSide()) && gtt.getLockedAmount() > 0) {
                    try {
                        walletClient.unlockFunds(gtt.getUserId(), gtt.getGttId(), gtt.getLockedAmount(),
                                "GTT cascade cancel — parent order " + parentOrderId);
                    } catch (Exception e) {
                        log.error("Failed to unlock wallet on cascade cancel gttId={} amount={}",
                                gtt.getGttId(), gtt.getLockedAmount(), e);
                    }
                }
                triggerEngine.removeFromCache(gtt.getGttId(), gtt.getTicker());
                cancelled++;
            } catch (Exception e) {
                log.error("Failed to cascade-cancel gttId={} for parentOrder={}", gtt.getGttId(), parentOrderId, e);
            }
        }
        if (cancelled > 0) {
            log.info("Cascade-cancelled {} GTT orders for parentOrder={}", cancelled, parentOrderId);
        }
        return cancelled;
    }

    public Page<GttResponse> getUserGtts(UUID userId, String status, Pageable pageable) {
        Page<GttOrder> page;
        if (status != null && !status.isBlank()) {
            page = gttOrderRepository.findByUserIdAndStatusOrderByCreatedAtDesc(userId, status.toUpperCase(), pageable);
        } else {
            page = gttOrderRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable);
        }
        return page.map(this::toResponse);
    }

    public GttResponse getGtt(UUID userId, UUID gttId) {
        GttOrder gtt = gttOrderRepository.findByGttIdAndUserId(gttId, userId)
                .orElseThrow(() -> new GttNotFoundException("GTT order not found: " + gttId));
        return toResponse(gtt);
    }

    private long calculateLockAmount(CreateGttRequest request) {
        // For LIMIT orders, lock at limit price * qty
        // For MARKET orders, lock at trigger price * qty (best estimate)
        long priceForLock = "LIMIT".equals(request.getOrderType()) && request.getLimitPrice() != null
                ? request.getLimitPrice()
                : request.getTriggerPrice();
        return Math.multiplyExact(priceForLock, request.getQty());
    }

    private GttResponse toResponse(GttOrder gtt) {
        return GttResponse.builder()
                .gttId(gtt.getGttId())
                .ticker(gtt.getTicker())
                .triggerPrice(gtt.getTriggerPrice())
                .compareType(gtt.getCompareType())
                .orderType(gtt.getOrderType())
                .side(gtt.getSide())
                .limitPrice(gtt.getLimitPrice())
                .qty(gtt.getQty())
                .lockedAmount(gtt.getLockedAmount())
                .status(gtt.getStatus())
                .createdAt(gtt.getCreatedAt())
                .triggeredAt(gtt.getTriggeredAt())
                .parentOrderId(gtt.getParentOrderId())
                .build();
    }

    public static class GttNotFoundException extends RuntimeException {
        public GttNotFoundException(String message) {
            super(message);
        }
    }

    public static class GttValidationException extends RuntimeException {
        public GttValidationException(String message) {
            super(message);
        }
    }
}
