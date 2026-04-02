package com.broker.gtt.engine;

import com.broker.gtt.client.OrderClient;
import com.broker.gtt.client.WalletClient;
import com.broker.gtt.model.entity.GttOrder;
import com.broker.gtt.repository.GttOrderRepository;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Component
public class GttTriggerEngine {

    private final GttOrderRepository gttOrderRepository;
    private final OrderClient orderClient;
    private final WalletClient walletClient;
    private final StringRedisTemplate redisTemplate;
    private final TransactionTemplate transactionTemplate;

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    /**
     * In-memory cache snapshot. Swapped atomically on refresh.
     * The live ConcurrentHashMaps allow concurrent reads + targeted adds/removes between refreshes.
     */
    private volatile ConcurrentHashMap<String, Set<UUID>> pendingGttsByTicker = new ConcurrentHashMap<>();
    private volatile ConcurrentHashMap<UUID, GttOrder> gttCache = new ConcurrentHashMap<>();

    public GttTriggerEngine(GttOrderRepository gttOrderRepository, OrderClient orderClient,
                            WalletClient walletClient, StringRedisTemplate redisTemplate,
                            TransactionTemplate transactionTemplate) {
        this.gttOrderRepository = gttOrderRepository;
        this.orderClient = orderClient;
        this.walletClient = walletClient;
        this.redisTemplate = redisTemplate;
        this.transactionTemplate = transactionTemplate;
    }

    @PostConstruct
    public void loadCache() {
        refreshCache();
    }

    @Scheduled(fixedDelayString = "${broker.gtt.cache-refresh-ms:30000}")
    public void refreshCache() {
        List<GttOrder> allPending = gttOrderRepository.findByStatus("PENDING");
        ConcurrentHashMap<String, Set<UUID>> newTickerMap = new ConcurrentHashMap<>();
        ConcurrentHashMap<UUID, GttOrder> newGttMap = new ConcurrentHashMap<>();

        for (GttOrder gtt : allPending) {
            newTickerMap.computeIfAbsent(gtt.getTicker(), k -> ConcurrentHashMap.newKeySet()).add(gtt.getGttId());
            newGttMap.put(gtt.getGttId(), gtt);
        }

        // Atomic swap — readers see old or new, never empty
        this.gttCache = newGttMap;
        this.pendingGttsByTicker = newTickerMap;

        log.debug("GTT cache refreshed: {} orders across {} tickers", allPending.size(), newTickerMap.size());
    }

    /** Called by GttService when a new GTT is created */
    public void addToCache(GttOrder gtt) {
        gttCache.put(gtt.getGttId(), gtt);
        pendingGttsByTicker.computeIfAbsent(gtt.getTicker(), k -> ConcurrentHashMap.newKeySet()).add(gtt.getGttId());
    }

    /** Called by GttService when a GTT is cancelled */
    public void removeFromCache(UUID gttId, String ticker) {
        gttCache.remove(gttId);
        Set<UUID> ids = pendingGttsByTicker.get(ticker);
        if (ids != null) {
            ids.remove(gttId);
            if (ids.isEmpty()) pendingGttsByTicker.remove(ticker);
        }
    }

    /**
     * Evaluate all PENDING GTT orders for a given ticker against the current LTP.
     * Uses in-memory cache instead of DB queries for each tick.
     */
    public void evaluate(String ticker, long ltp) {
        if (!isMarketOpen()) {
            return;
        }

        String status = redisTemplate.opsForValue().get("ticker_status:" + ticker);
        if ("HALTED".equals(status)) {
            log.debug("Skipping GTT evaluation for halted ticker: {}", ticker);
            return;
        }

        Set<UUID> gttIds = pendingGttsByTicker.get(ticker);
        if (gttIds == null || gttIds.isEmpty()) return;

        for (UUID gttId : gttIds) {
            GttOrder gtt = gttCache.get(gttId);
            if (gtt != null && "PENDING".equals(gtt.getStatus()) && shouldTrigger(gtt, ltp)) {
                triggerGtt(gtt);
            }
        }
    }

    private boolean shouldTrigger(GttOrder gtt, long ltp) {
        return switch (gtt.getCompareType()) {
            case "GTE" -> ltp >= gtt.getTriggerPrice();
            case "LTE" -> ltp <= gtt.getTriggerPrice();
            default -> false;
        };
    }

    void triggerGtt(GttOrder gtt) {
        // Use TransactionTemplate instead of @Transactional to avoid self-invocation proxy bypass
        // First transaction: atomically set status to TRIGGERING
        GttOrder fresh = transactionTemplate.execute(status -> {
            GttOrder dbGtt = gttOrderRepository.findById(gtt.getGttId()).orElse(null);
            if (dbGtt == null || !"PENDING".equals(dbGtt.getStatus())) {
                return null;
            }
            dbGtt.setStatus("TRIGGERING");
            dbGtt.setUpdatedAt(Instant.now());
            return gttOrderRepository.save(dbGtt);
        });

        if (fresh == null) {
            removeFromCache(gtt.getGttId(), gtt.getTicker());
            return;
        }

        try {
            // For BUY orders, unlock the pre-locked funds first;
            // broker-order's saga will lock funds again for the actual order.
            if ("BUY".equals(fresh.getSide()) && fresh.getLockedAmount() > 0) {
                walletClient.unlockFunds(
                        fresh.getUserId(),
                        fresh.getGttId(),
                        fresh.getLockedAmount(),
                        "GTT triggered — releasing pre-lock for order placement"
                );
            }

            // Place order via broker-order service
            orderClient.placeOrder(
                    fresh.getUserId(),
                    fresh.getTicker(),
                    fresh.getSide(),
                    fresh.getOrderType(),
                    fresh.getLimitPrice(),
                    fresh.getQty()
            );

            // Second transaction: mark as TRIGGERED
            transactionTemplate.executeWithoutResult(status -> {
                fresh.setStatus("TRIGGERED");
                fresh.setTriggeredAt(Instant.now());
                gttOrderRepository.save(fresh);
            });

            log.info("GTT triggered: gttId={} ticker={} side={} qty={}",
                    fresh.getGttId(), fresh.getTicker(), fresh.getSide(), fresh.getQty());

        } catch (OrderClient.OrderServiceException e) {
            log.error("GTT trigger failed (order service): gttId={}", fresh.getGttId(), e);
            reLockIfNeeded(fresh);
            resetToPending(fresh);

        } catch (WalletClient.WalletException e) {
            log.error("GTT trigger failed (wallet unlock): gttId={}", fresh.getGttId(), e);
            resetToPending(fresh);

        } catch (Exception e) {
            log.error("GTT trigger failed unexpectedly: gttId={}", fresh.getGttId(), e);
            reLockIfNeeded(fresh);
            resetToPending(fresh);

        } finally {
            // Remove from cache — will be re-added on next refresh if still PENDING
            removeFromCache(gtt.getGttId(), gtt.getTicker());
        }
    }

    private void resetToPending(GttOrder gtt) {
        transactionTemplate.executeWithoutResult(status -> {
            gtt.setStatus("PENDING");
            gttOrderRepository.save(gtt);
        });
    }

    private void reLockIfNeeded(GttOrder gtt) {
        if ("BUY".equals(gtt.getSide()) && gtt.getLockedAmount() > 0) {
            try {
                walletClient.lockFunds(
                        gtt.getUserId(),
                        gtt.getGttId(),
                        gtt.getLockedAmount(),
                        "GTT trigger failed — re-locking funds"
                );
            } catch (Exception ex) {
                log.error("CRITICAL: Failed to re-lock funds after GTT trigger failure: gttId={} amount={}",
                        gtt.getGttId(), gtt.getLockedAmount(), ex);
            }
        }
    }

    /**
     * Sweeper: recover GTT orders stuck in TRIGGERING state (pod crash, OOM, etc.).
     * Resets them to PENDING so the next cache refresh picks them up again.
     */
    @Scheduled(fixedDelayString = "${broker.gtt.triggering-sweeper-ms:300000}")
    public void recoverStuckTriggeringOrders() {
        Instant cutoff = Instant.now().minusSeconds(120);
        Integer reset = transactionTemplate.execute(status ->
                gttOrderRepository.resetStuckTriggeringOrders(cutoff)
        );
        if (reset != null && reset > 0) {
            log.warn("Recovered {} GTT orders stuck in TRIGGERING state", reset);
            refreshCache();
        }
    }

    /**
     * Sweeper: recover locked funds for CANCELLED GTT orders whose wallet unlock failed.
     * Retries the unlock and zeroes out lockedAmount on success.
     */
    @Scheduled(fixedDelayString = "${broker.gtt.unlock-recovery-ms:600000}")
    public void recoverStuckCancelledUnlocks() {
        List<GttOrder> stuck = gttOrderRepository.findCancelledWithLockedFunds();
        for (GttOrder gtt : stuck) {
            try {
                walletClient.unlockFunds(gtt.getUserId(), gtt.getGttId(), gtt.getLockedAmount(),
                        "GTT cancel recovery — releasing stuck locked funds");
                transactionTemplate.executeWithoutResult(status -> {
                    gtt.setLockedAmount(0);
                    gtt.setUpdatedAt(Instant.now());
                    gttOrderRepository.save(gtt);
                });
                log.info("Recovered stuck locked funds: gttId={} amount={}", gtt.getGttId(), gtt.getLockedAmount());
            } catch (Exception e) {
                log.warn("Unlock recovery still failing for gttId={}: {}", gtt.getGttId(), e.getMessage());
            }
        }
    }

    private boolean isMarketOpen() {
        ZonedDateTime now = ZonedDateTime.now(IST);
        DayOfWeek day = now.getDayOfWeek();
        if (day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY) {
            return false;
        }
        LocalTime time = now.toLocalTime();
        LocalTime open = LocalTime.of(9, 15);
        LocalTime close = LocalTime.of(15, 30);
        return !time.isBefore(open) && !time.isAfter(close);
    }
}
