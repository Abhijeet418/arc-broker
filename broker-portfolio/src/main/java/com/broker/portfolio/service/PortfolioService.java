package com.broker.portfolio.service;

import com.broker.portfolio.dto.PortfolioSummaryResponse;
import com.broker.portfolio.dto.PositionResponse;
import com.broker.portfolio.event.TradeEvent;
import com.broker.portfolio.model.Position;
import com.broker.portfolio.model.ProcessedTrade;
import com.broker.portfolio.repository.PositionRepository;
import com.broker.portfolio.repository.ProcessedTradeRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class PortfolioService {

    private final PositionRepository positionRepository;
    private final ProcessedTradeRepository processedTradeRepository;
    private final StringRedisTemplate redisTemplate;

    private static final String LTP_KEY_PREFIX = "ltp:";

    // ──────────────── TRADE APPLICATION ────────────────

    /**
     * Apply a trade fill to the user's position for that ticker.
     * BUY  → increase qty, recalculate weighted avg buy price
     * SELL → decrease qty, realize P&L based on avg buy price vs sell price
     */
    @Transactional
    public void applyTrade(TradeEvent event) {
        // Idempotency: skip if this tradeId was already processed
        if (processedTradeRepository.existsByTradeId(event.getTradeId())) {
            log.info("Duplicate trade event, skipping: tradeId={}", event.getTradeId());
            return;
        }

        Position position = positionRepository.findByUserIdAndTicker(event.getUserId(), event.getTicker())
                .orElseGet(() -> Position.builder()
                        .positionId(UUID.randomUUID())
                        .userId(event.getUserId())
                        .ticker(event.getTicker())
                        .qty(0)
                        .avgBuyPrice(0)
                        .realizedPnl(0)
                        .updatedAt(Instant.now())
                        .build());

        if ("BUY".equalsIgnoreCase(event.getSide())) {
            applyBuy(position, event.getPrice(), event.getQty());
        } else {
            applySell(position, event.getPrice(), event.getQty());
        }

        position.setUpdatedAt(Instant.now());
        positionRepository.save(position);

        // Record this trade as processed (PK constraint prevents duplicates)
        processedTradeRepository.save(ProcessedTrade.builder()
                .tradeId(event.getTradeId())
                .userId(event.getUserId())
                .build());

        log.info("Position updated: user={} ticker={} qty={} avgBuy={} realizedPnl={}",
                event.getUserId(), event.getTicker(), position.getQty(),
                position.getAvgBuyPrice(), position.getRealizedPnl());
    }

    /**
     * BUY: weighted average price calculation.
     * newAvg = (oldQty * oldAvg + fillQty * fillPrice) / (oldQty + fillQty)
     */
    private void applyBuy(Position pos, long fillPrice, long fillQty) {
        long oldValue = Math.multiplyExact(pos.getQty(), pos.getAvgBuyPrice());
        long addedValue = Math.multiplyExact(fillQty, fillPrice);
        long newQty = Math.addExact(pos.getQty(), fillQty);

        // Avoid division by zero (shouldn't happen since fillQty > 0)
        // Round to nearest paise instead of truncating
        long newAvg = newQty > 0 ? (Math.addExact(oldValue, addedValue) + newQty / 2) / newQty : 0;

        pos.setQty(newQty);
        pos.setAvgBuyPrice(newAvg);
    }

    /**
     * SELL: realize P&L.
     * realizedPnl += fillQty * (sellPrice - avgBuyPrice)
     * qty -= fillQty (can go negative for short positions)
     * avgBuyPrice stays the same (only changes on BUY)
     */
    private void applySell(Position pos, long sellPrice, long fillQty) {
        long pnl = Math.multiplyExact(fillQty, sellPrice - pos.getAvgBuyPrice());
        pos.setRealizedPnl(Math.addExact(pos.getRealizedPnl(), pnl));
        pos.setQty(Math.subtractExact(pos.getQty(), fillQty));

        // If position is fully closed, reset avg buy price
        if (pos.getQty() == 0) {
            pos.setAvgBuyPrice(0);
        }
    }

    // ──────────────── QUERY ────────────────

    /**
     * Get all positions for a user (including zero-qty for history).
     */
    public PortfolioSummaryResponse getPortfolio(UUID userId, boolean activeOnly) {
        List<Position> positions;
        if (activeOnly) {
            positions = positionRepository.findByUserIdAndQtyGreaterThanOrderByTickerAsc(userId, 0);
        } else {
            positions = positionRepository.findByUserIdOrderByTickerAsc(userId);
        }

        List<PositionResponse> positionResponses = positions.stream()
                .map(this::toResponse)
                .toList();

        long totalInvested = positionResponses.stream().mapToLong(PositionResponse::getInvestedValue).sum();
        long totalCurrent = positionResponses.stream().mapToLong(PositionResponse::getCurrentValue).sum();
        long totalUnrealized = positionResponses.stream().mapToLong(PositionResponse::getUnrealizedPnl).sum();
        long totalRealized = positionResponses.stream().mapToLong(PositionResponse::getRealizedPnl).sum();

        return PortfolioSummaryResponse.builder()
                .totalInvestedValue(totalInvested)
                .totalCurrentValue(totalCurrent)
                .totalUnrealizedPnl(totalUnrealized)
                .totalRealizedPnl(totalRealized)
                .positions(positionResponses)
                .build();
    }

    /**
     * Get a single position for a user + ticker.
     */
    public PositionResponse getPosition(UUID userId, String ticker) {
        Position position = positionRepository.findByUserIdAndTicker(userId, ticker.toUpperCase())
                .orElse(Position.builder()
                        .positionId(UUID.randomUUID())
                        .userId(userId)
                        .ticker(ticker.toUpperCase())
                        .qty(0)
                        .avgBuyPrice(0)
                        .realizedPnl(0)
                        .updatedAt(Instant.now())
                        .build());
        return toResponse(position);
    }

    // ──────────────── HELPERS ────────────────

    private PositionResponse toResponse(Position pos) {
        long investedValue = Math.multiplyExact(pos.getQty(), pos.getAvgBuyPrice());
        Long ltp = getLtp(pos.getTicker());
        long currentValue = (ltp != null) ? Math.multiplyExact(pos.getQty(), ltp) : 0;
        long unrealizedPnl = (ltp != null) ? currentValue - investedValue : 0;

        return PositionResponse.builder()
                .ticker(pos.getTicker())
                .qty(pos.getQty())
                .avgBuyPrice(pos.getAvgBuyPrice())
                .investedValue(investedValue)
                .currentValue(currentValue)
                .unrealizedPnl(unrealizedPnl)
                .realizedPnl(pos.getRealizedPnl())
                .build();
    }

    private Long getLtp(String ticker) {
        String value = redisTemplate.opsForValue().get(LTP_KEY_PREFIX + ticker);
        if (value == null) return null;
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
