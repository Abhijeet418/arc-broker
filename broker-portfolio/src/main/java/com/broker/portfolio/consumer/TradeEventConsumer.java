package com.broker.portfolio.consumer;

import com.broker.portfolio.event.TradeEvent;
import com.broker.portfolio.service.PortfolioService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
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

    private final PortfolioService portfolioService;
    private final ObjectMapper objectMapper;

    private static final int MAX_RETRIES = 5;
    private static final long RETRY_BASE_DELAY_MS = 50;

    @KafkaListener(topics = "trade.events", groupId = "portfolio-service")
    public void onTradeEvent(String message) {
        TradeEvent event;
        try {
            event = objectMapper.readValue(message, TradeEvent.class);
        } catch (JsonProcessingException e) {
            log.error("Failed to deserialize trade event: {}", message, e);
            return;
        }

        for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
            try {
                portfolioService.applyTrade(event);
                return;
            } catch (ObjectOptimisticLockingFailureException e) {
                log.warn("Optimistic lock conflict on position update (attempt {}/{}): tradeId={}",
                        attempt, MAX_RETRIES, event.getTradeId());
                if (attempt == MAX_RETRIES) {
                    log.error("CRITICAL: Exhausted retries for portfolio update: tradeId={}",
                            event.getTradeId(), e);
                    throw e;
                }
                try {
                    Thread.sleep(RETRY_BASE_DELAY_MS * attempt);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new RuntimeException("Interrupted during retry", ie);
                }
            } catch (DataIntegrityViolationException e) {
                // Duplicate trade already applied
                log.info("Trade already applied to portfolio (constraint): tradeId={}", event.getTradeId());
                return;
            } catch (Exception e) {
                log.error("Failed to apply trade to portfolio: tradeId={} userId={} ticker={}",
                        event.getTradeId(), event.getUserId(), event.getTicker(), e);
                throw new RuntimeException(e);
            }
        }
    }
}
