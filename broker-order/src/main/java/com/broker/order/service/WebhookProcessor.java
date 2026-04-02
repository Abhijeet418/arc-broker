package com.broker.order.service;

import com.broker.order.dto.WebhookTradePayload;
import com.broker.order.event.TradeEvent;
import com.broker.order.model.BrokerOrder;
import com.broker.order.model.Outbox;
import com.broker.order.model.ProcessedWebhook;
import com.broker.order.repository.BrokerOrderRepository;
import com.broker.order.repository.OutboxRepository;
import com.broker.order.repository.ProcessedWebhookRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Processes trade fill webhooks from the exchange.
 * Updates BrokerOrder and writes a TradeEvent to the outbox for downstream consumers.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WebhookProcessor {

    private final BrokerOrderRepository orderRepository;
    private final OutboxRepository outboxRepository;
    private final ProcessedWebhookRepository processedWebhookRepository;
    private final ObjectMapper objectMapper;

    @Transactional
    public void processTradeFill(WebhookTradePayload payload) {
        // Idempotency check: skip if this tradeId was already processed
        if (processedWebhookRepository.existsByTradeId(payload.getTradeId())) {
            log.info("Duplicate webhook for tradeId={}, skipping", payload.getTradeId());
            return;
        }

        BrokerOrder order = orderRepository.findByExchangeOrderId(payload.getOrderId())
                .orElseThrow(() -> {
                    log.warn("Webhook received for unknown exchange orderId={}", payload.getOrderId());
                    return new IllegalArgumentException("Unknown exchange order: " + payload.getOrderId());
                });

        // Record this webhook as processed (PK constraint prevents duplicates)
        processedWebhookRepository.save(ProcessedWebhook.builder()
                .tradeId(payload.getTradeId())
                .brokerOrderId(order.getBrokerOrderId())
                .build());

        // Update filled qty and cost
        long fillCost = Math.multiplyExact(payload.getPrice(), payload.getQty());
        long newFilledQty = Math.addExact(order.getFilledQty(), payload.getQty());
        long newFilledCost = Math.addExact(order.getFilledCost(), fillCost);
        order.setFilledQty(newFilledQty);
        order.setFilledCost(newFilledCost);

        String newStatus = newFilledQty >= order.getQty() ? "FILLED" : "PARTIALLY_FILLED";
        order.setStatus(newStatus);
        order.setUpdatedAt(Instant.now());
        orderRepository.save(order);

        // Publish trade event via outbox
        TradeEvent tradeEvent = TradeEvent.builder()
                .tradeId(payload.getTradeId())
                .brokerOrderId(order.getBrokerOrderId())
                .userId(order.getUserId())
                .ticker(payload.getTicker())
                .side(order.getSide())
                .price(payload.getPrice())
                .qty(payload.getQty())
                .lockedAmount(order.getLockedAmount())
                .filledCost(newFilledCost)
                .totalFilledQty(newFilledQty)
                .orderQty(order.getQty())
                .orderStatus(newStatus)
                .tradedAt(payload.getTradedAt())
                .build();

        saveOutbox("trade.events", order.getUserId().toString(), tradeEvent);

        log.info("Processed trade fill: tradeId={} orderId={} filled={}/{}",
                payload.getTradeId(), order.getBrokerOrderId(), newFilledQty, order.getQty());
    }

    private void saveOutbox(String topic, String partitionKey, Object payload) {
        try {
            Outbox outbox = Outbox.builder()
                    .outboxId(UUID.randomUUID())
                    .topic(topic)
                    .partitionKey(partitionKey)
                    .payload(objectMapper.writeValueAsString(payload))
                    .status("PENDING")
                    .createdAt(Instant.now())
                    .build();
            outboxRepository.save(outbox);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Failed to serialize trade event", e);
        }
    }
}
