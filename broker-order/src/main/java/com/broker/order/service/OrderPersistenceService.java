package com.broker.order.service;

import com.broker.order.dto.OrderResponse;
import com.broker.order.dto.PlaceOrderRequest;
import com.broker.order.event.OrderEvent;
import com.broker.order.model.BrokerOrder;
import com.broker.order.model.Outbox;
import com.broker.order.repository.BrokerOrderRepository;
import com.broker.order.repository.OutboxRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import com.broker.order.dto.ExchangeOrderResponse;

/**
 * Handles atomic persistence of BrokerOrder + Outbox.
 * Extracted from OrderSagaOrchestrator to ensure @Transactional works via Spring proxy.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderPersistenceService {

    private final BrokerOrderRepository orderRepository;
    private final OutboxRepository outboxRepository;
    private final ObjectMapper objectMapper;

    @Transactional
    public BrokerOrder persistOrder(UUID brokerOrderId, UUID userId, UUID clientOrderId,
                                     ExchangeOrderResponse exOrder, long lockedAmount,
                                     PlaceOrderRequest request, UUID parentOrderId) {
        BrokerOrder order = BrokerOrder.builder()
                .brokerOrderId(brokerOrderId)
                .userId(userId)
                .exchangeOrderId(exOrder.getOrderId())
                .clientOrderId(clientOrderId)
                .ticker(request.getTicker())
                .side(request.getSide().toUpperCase())
                .orderType(request.getOrderType().toUpperCase())
                .price(request.getPrice())
                .qty(request.getQty())
                .filledQty(exOrder.getFilledQty())
                .lockedAmount(lockedAmount)
                .status(exOrder.getStatus() != null ? exOrder.getStatus().toUpperCase() : "OPEN")
                .parentOrderId(parentOrderId)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();

        orderRepository.save(order);

        OrderEvent event = OrderEvent.builder()
                .eventType("PLACED")
                .brokerOrderId(brokerOrderId)
                .userId(userId)
                .ticker(order.getTicker())
                .side(order.getSide())
                .orderType(order.getOrderType())
                .price(order.getPrice())
                .qty(order.getQty())
                .filledQty(order.getFilledQty())
                .lockedAmount(lockedAmount)
                .status(order.getStatus())
                .timestamp(Instant.now())
                .build();

        saveOutbox("order.events", userId.toString(), event);

        return order;
    }

    @Transactional
    public BrokerOrder updateOrderStatus(BrokerOrder order, String newStatus, String eventType) {
        order.setStatus(newStatus);
        order.setUpdatedAt(Instant.now());
        orderRepository.save(order);

        OrderEvent event = OrderEvent.builder()
                .eventType(eventType)
                .brokerOrderId(order.getBrokerOrderId())
                .userId(order.getUserId())
                .ticker(order.getTicker())
                .side(order.getSide())
                .orderType(order.getOrderType())
                .price(order.getPrice())
                .qty(order.getQty())
                .filledQty(order.getFilledQty())
                .lockedAmount(order.getLockedAmount())
                .status(newStatus)
                .timestamp(Instant.now())
                .build();

        saveOutbox("order.events", order.getUserId().toString(), event);

        return order;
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
            throw new RuntimeException("Failed to serialize outbox payload", e);
        }
    }

    /**
     * Records a failed compensation attempt for manual resolution.
     * Written as an outbox entry on a dedicated topic so it triggers alerts.
     */
    @Transactional
    public void recordFailedCompensation(UUID userId, UUID brokerOrderId, long amount, String reason) {
        try {
            String payload = objectMapper.writeValueAsString(Map.of(
                    "type", "FAILED_COMPENSATION",
                    "userId", userId.toString(),
                    "brokerOrderId", brokerOrderId.toString(),
                    "amount", amount,
                    "reason", reason,
                    "timestamp", Instant.now().toString()
            ));
            Outbox outbox = Outbox.builder()
                    .outboxId(UUID.randomUUID())
                    .topic("compensation.failures")
                    .partitionKey(userId.toString())
                    .payload(payload)
                    .status("PENDING")
                    .createdAt(Instant.now())
                    .build();
            outboxRepository.save(outbox);
        } catch (JsonProcessingException e) {
            log.error("Failed to record failed compensation for order={}", brokerOrderId, e);
        }
    }
}
