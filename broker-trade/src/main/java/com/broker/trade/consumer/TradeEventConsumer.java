package com.broker.trade.consumer;

import com.broker.trade.event.TradeEvent;
import com.broker.trade.model.Trade;
import com.broker.trade.repository.TradeRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class TradeEventConsumer {

    private final TradeRepository tradeRepository;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = "trade.events", groupId = "trade-service")
    public void onTradeEvent(String message) {
        TradeEvent event;
        try {
            event = objectMapper.readValue(message, TradeEvent.class);
        } catch (JsonProcessingException e) {
            log.error("Failed to deserialize trade event: {}", message, e);
            return;
        }

        // Idempotency: skip if we already persisted this exchange trade
        if (tradeRepository.findByExchangeTradeId(event.getTradeId()).isPresent()) {
            log.info("Duplicate trade event, skipping: exchangeTradeId={}", event.getTradeId());
            return;
        }

        Trade trade = Trade.builder()
                .tradeId(UUID.randomUUID())
                .brokerOrderId(event.getBrokerOrderId())
                .userId(event.getUserId())
                .exchangeTradeId(event.getTradeId())
                .ticker(event.getTicker())
                .side(event.getSide())
                .price(event.getPrice())
                .qty(event.getQty())
                .tradedAt(event.getTradedAt())
                .build();

        tradeRepository.save(trade);
        log.info("Persisted trade: exchangeTradeId={} ticker={} side={} price={} qty={}",
                event.getTradeId(), event.getTicker(), event.getSide(), event.getPrice(), event.getQty());
    }
}
