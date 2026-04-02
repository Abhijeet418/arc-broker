package com.broker.notification.consumer;

import com.broker.notification.service.NotificationService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class EventConsumer {

    private final NotificationService notificationService;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = "order.events", groupId = "notification-service")
    public void onOrderEvent(String message) {
        try {
            JsonNode node = objectMapper.readTree(message);
            JsonNode userIdNode = node.get("userId");
            if (userIdNode == null || userIdNode.isNull()) {
                log.warn("Order event missing userId, skipping: {}", message);
                return;
            }
            UUID userId = UUID.fromString(userIdNode.asText());
            String eventType = node.has("eventType") ? node.get("eventType").asText() : "";
            String status = node.has("status") ? node.get("status").asText() : eventType;
            String ticker = node.has("ticker") ? node.get("ticker").asText() : "";
            String side = node.has("side") ? node.get("side").asText() : "";
            long qty = node.has("qty") ? node.get("qty").asLong() : 0;
            String orderType = node.has("orderType") ? node.get("orderType").asText() : "";
            UUID orderId = node.has("brokerOrderId") ? UUID.fromString(node.get("brokerOrderId").asText()) : null;

            String title;
            String body;

            switch (status.toUpperCase()) {
                case "PLACED" -> {
                    title = "Order placed";
                    body = String.format("%s %s %d %s", orderType, side, qty, ticker);
                }
                case "FILLED" -> {
                    title = "Order filled";
                    body = String.format("Your %s order for %d %s has been filled", side, qty, ticker);
                }
                case "CANCELLED" -> {
                    title = "Order cancelled";
                    body = String.format("Your %s order for %d %s was cancelled", side, qty, ticker);
                }
                default -> {
                    title = "Order " + status.toLowerCase();
                    body = String.format("%s %d %s — %s", side, qty, ticker, status.toLowerCase());
                }
            }

            notificationService.createAndPush(userId, "ORDER", title, body, orderId);
        } catch (Exception e) {
            log.error("Failed to process order event: {}", message, e);
        }
    }

    @KafkaListener(topics = "trade.events", groupId = "notification-service")
    public void onTradeEvent(String message) {
        try {
            JsonNode node = objectMapper.readTree(message);
            JsonNode userIdNode = node.get("userId");
            if (userIdNode == null || userIdNode.isNull()) {
                log.warn("Trade event missing userId, skipping: {}", message);
                return;
            }
            UUID userId = UUID.fromString(userIdNode.asText());
            String ticker = node.has("ticker") ? node.get("ticker").asText() : "";
            String side = node.has("side") ? node.get("side").asText() : "";
            long qty = node.has("qty") ? node.get("qty").asLong() : 0;
            long price = node.has("price") ? node.get("price").asLong() : 0;
            UUID tradeId = node.has("tradeId") ? UUID.fromString(node.get("tradeId").asText()) : null;

            String title = "Trade executed";
            String body = String.format("%s %d %s @ \u20b9%.2f", side, qty, ticker, price / 100.0);

            notificationService.createAndPush(userId, "TRADE", title, body, tradeId);
        } catch (Exception e) {
            log.error("Failed to process trade event: {}", message, e);
        }
    }

    /**
     * Only notify for user-visible wallet events (top-ups, withdrawals, trade settlements).
     * Skip internal lock/unlock operations to reduce noise.
     */
    @KafkaListener(topics = "wallet.events", groupId = "notification-service")
    public void onWalletEvent(String message) {
        try {
            JsonNode node = objectMapper.readTree(message);
            JsonNode userIdNode = node.get("userId");
            if (userIdNode == null || userIdNode.isNull()) {
                log.warn("Wallet event missing userId, skipping: {}", message);
                return;
            }
            UUID userId = UUID.fromString(userIdNode.asText());
            // WalletEvent uses "type" field, not "action"
            String type = node.has("type") ? node.get("type").asText() : "";
            long amount = node.has("amount") ? node.get("amount").asLong() : 0;
            String description = node.has("description") ? node.get("description").asText() : "";

            // Only notify for user-visible events
            String title;
            String body;
            switch (type.toUpperCase()) {
                case "TOPUP" -> {
                    title = "Funds added";
                    body = String.format("\u20b9%.2f added to your wallet", amount / 100.0);
                }
                case "WITHDRAWAL" -> {
                    title = "Withdrawal processed";
                    body = String.format("\u20b9%.2f withdrawn from wallet", amount / 100.0);
                }
                case "DEBITED" -> {
                    title = "Purchase settled";
                    body = String.format("\u20b9%.2f debited for trade", amount / 100.0);
                }
                case "CREDITED" -> {
                    title = "Sale proceeds";
                    body = String.format("\u20b9%.2f credited from trade", amount / 100.0);
                }
                default -> {
                    // Skip internal events like LOCKED, UNLOCKED
                    return;
                }
            }

            notificationService.createAndPush(userId, "WALLET", title, body, null);
        } catch (Exception e) {
            log.error("Failed to process wallet event: {}", message, e);
        }
    }
}
