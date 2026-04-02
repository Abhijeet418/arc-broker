package com.broker.order.client;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

/**
 * HTTP client for broker-gtt service.
 * Used to delegate STOP orders as GTT orders (since they are functionally equivalent).
 */
@Slf4j
@Component
public class GttClient {

    private final WebClient webClient;
    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    public GttClient(@Qualifier("gttWebClient") WebClient webClient) {
        this.webClient = webClient;
    }

    /**
     * Create a GTT order that acts as a STOP order.
     * STOP BUY → GTT with compareType=GTE, orderType=MARKET
     * STOP SELL → GTT with compareType=LTE, orderType=MARKET
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> createGtt(UUID userId, String ticker, String side,
                                          long triggerPrice, long qty) {
        return createGtt(userId, ticker, side, triggerPrice, qty, null);
    }

    /**
     * Create a GTT order, optionally linked to a parent broker order for cascade cancel.
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> createGtt(UUID userId, String ticker, String side,
                                          long triggerPrice, long qty, UUID parentOrderId) {
        String compareType = "BUY".equalsIgnoreCase(side) ? "GTE" : "LTE";

        Map<String, Object> body = new java.util.HashMap<>();
        body.put("ticker", ticker);
        body.put("triggerPrice", triggerPrice);
        body.put("compareType", compareType);
        body.put("orderType", "MARKET");
        body.put("side", side.toUpperCase());
        body.put("qty", qty);
        if (parentOrderId != null) {
            body.put("parentOrderId", parentOrderId.toString());
        }

        try {
            Map<String, Object> response = webClient.post()
                    .uri("/api/gtt")
                    .header("X-User-Id", userId.toString())
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block(TIMEOUT);
            return response;
        } catch (WebClientResponseException e) {
            log.error("GTT creation failed: userId={} ticker={} status={} body={}",
                    userId, ticker, e.getStatusCode(), e.getResponseBodyAsString());
            throw new GttServiceException("GTT creation failed: " + e.getResponseBodyAsString(), e);
        } catch (WebClientRequestException e) {
            log.warn("GTT service unreachable: userId={} ticker={} error={}",
                    userId, ticker, e.getMessage());
            throw new GttServiceException("GTT service unreachable", e);
        }
    }

    public static class GttServiceException extends RuntimeException {
        public GttServiceException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    /**
     * Cascade-cancel all PENDING GTTs linked to a parent broker order.
     */
    public void cancelByParentOrder(UUID parentOrderId) {
        try {
            webClient.delete()
                    .uri("/api/gtt/internal/by-parent/{parentOrderId}", parentOrderId)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block(TIMEOUT);
        } catch (Exception e) {
            log.warn("Failed to cascade-cancel GTTs for parentOrder={}: {}", parentOrderId, e.getMessage());
        }
    }
}
