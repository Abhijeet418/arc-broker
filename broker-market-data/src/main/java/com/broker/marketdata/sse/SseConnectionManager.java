package com.broker.marketdata.sse;

import com.broker.marketdata.config.ExchangeConfig;
import com.broker.marketdata.dto.ExchangeTickersResponse;
import com.broker.marketdata.service.MarketDataProcessor;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages SSE connections to the exchange for all active tickers.
 *
 * On startup: fetches tickers from exchange, opens one SSE connection per active ticker.
 * Periodically: checks for new tickers and reconnects stale connections.
 * On shutdown: cleanly disposes all connections.
 *
 * Handles exchange EC2 being offline gracefully — SSE connections auto-retry.
 */
@Slf4j
@Component
public class SseConnectionManager {

    private final WebClient webClient;
    private final ExchangeConfig config;
    private final MarketDataProcessor processor;
    private final ObjectMapper objectMapper;
    private final StringRedisTemplate redisTemplate;
    private final Map<String, SseTickerConnection> connections = new ConcurrentHashMap<>();

    public SseConnectionManager(WebClient exchangeWebClient, ExchangeConfig config,
                                 MarketDataProcessor processor, ObjectMapper objectMapper,
                                 StringRedisTemplate redisTemplate) {
        this.webClient = exchangeWebClient;
        this.config = config;
        this.processor = processor;
        this.objectMapper = objectMapper;
        this.redisTemplate = redisTemplate;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        log.info("Market data service starting — fetching tickers from exchange");
        refreshTickers();
    }

    /**
     * Periodically check for new tickers and reconnect dead connections.
     * Runs every 60 seconds.
     */
    @Scheduled(fixedDelay = 60000, initialDelay = 60000)
    public void refreshTickers() {
        List<String> activeTickers;
        try {
            activeTickers = fetchActiveTickers();
        } catch (Exception e) {
            log.warn("Failed to fetch tickers from exchange (EC2 may be offline): {}", e.getMessage());
            return;
        }

        if (activeTickers.isEmpty()) {
            log.warn("No active tickers returned from exchange");
            return;
        }

        log.info("Active tickers from exchange: {}", activeTickers);

        int reconnectCount = 0;
        for (String ticker : activeTickers) {
            SseTickerConnection existing = connections.get(ticker);
            if (existing == null || !existing.isConnected()) {
                // Stagger reconnections to avoid hitting 120 SSE cap simultaneously
                if (reconnectCount > 0) {
                    try { Thread.sleep(200); } catch (InterruptedException ignored) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
                log.info("Opening SSE connection for ticker: {}", ticker);
                SseTickerConnection conn = new SseTickerConnection(
                        ticker, webClient, config, processor, objectMapper);
                conn.connect();
                connections.put(ticker, conn);
                reconnectCount++;
            }
        }
    }

    private List<String> fetchActiveTickers() {
        ExchangeTickersResponse response = webClient.get()
                .uri("/tickers")
                .retrieve()
                .bodyToMono(ExchangeTickersResponse.class)
                .block(java.time.Duration.ofSeconds(10));

        if (response == null || !response.isSuccess() || response.getData() == null) {
            return List.of();
        }

        // Cache session open prices and ticker status in Redis
        for (ExchangeTickersResponse.TickerInfo ticker : response.getData()) {
            if (ticker.getSessionOpenPrice() != null && ticker.getSessionOpenPrice() > 0) {
                redisTemplate.opsForValue().set(
                        "session_open:" + ticker.getSymbol(),
                        String.valueOf(ticker.getSessionOpenPrice()));
            }
            // Cache ticker status for circuit breaker awareness (ACTIVE / HALTED)
            redisTemplate.opsForValue().set(
                    "ticker_status:" + ticker.getSymbol(),
                    ticker.getStatus());
        }

        return response.getData().stream()
                .filter(t -> "ACTIVE".equals(t.getStatus()))
                .map(ExchangeTickersResponse.TickerInfo::getSymbol)
                .toList();
    }

    @PreDestroy
    public void shutdown() {
        log.info("Shutting down SSE connections for {} tickers", connections.size());
        connections.values().forEach(SseTickerConnection::disconnect);
        connections.clear();
    }

    public Map<String, Boolean> getConnectionStatus() {
        Map<String, Boolean> status = new ConcurrentHashMap<>();
        connections.forEach((ticker, conn) -> status.put(ticker, conn.isConnected()));
        return status;
    }

    public int getActiveConnectionCount() {
        return (int) connections.values().stream().filter(SseTickerConnection::isConnected).count();
    }
}
