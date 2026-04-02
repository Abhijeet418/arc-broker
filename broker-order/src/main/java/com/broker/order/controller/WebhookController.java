package com.broker.order.controller;

import com.broker.order.dto.WebhookTradePayload;
import com.broker.order.service.WebhookProcessor;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Receives trade fill webhooks from the exchange.
 * The exchange POSTs WebhookTradePayload when an order gets filled.
 */
@Slf4j
@RestController
@RequestMapping("/webhook")
@RequiredArgsConstructor
public class WebhookController {

    private final WebhookProcessor webhookProcessor;

    private static final int MAX_RETRIES = 3;

    @PostMapping("/trade")
    public ResponseEntity<Map<String, String>> handleTradeFill(@Valid @RequestBody WebhookTradePayload payload) {
        log.info("Received trade webhook: tradeId={} orderId={} ticker={} side={} price={} qty={}",
                payload.getTradeId(), payload.getOrderId(), payload.getTicker(),
                payload.getSide(), payload.getPrice(), payload.getQty());

        for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
            try {
                webhookProcessor.processTradeFill(payload);
                return ResponseEntity.ok(Map.of("status", "ok"));
            } catch (ObjectOptimisticLockingFailureException e) {
                log.warn("Optimistic lock conflict on webhook processing (attempt {}/{}): tradeId={}",
                        attempt, MAX_RETRIES, payload.getTradeId());
                if (attempt == MAX_RETRIES) {
                    log.error("Exhausted retries for webhook tradeId={}", payload.getTradeId());
                    return ResponseEntity.status(409)
                            .body(Map.of("status", "conflict", "message", "Concurrent update, please retry"));
                }
                try {
                    Thread.sleep(50L * attempt);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        return ResponseEntity.ok(Map.of("status", "ok"));
    }
}
