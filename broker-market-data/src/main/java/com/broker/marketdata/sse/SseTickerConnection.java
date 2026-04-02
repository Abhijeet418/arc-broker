package com.broker.marketdata.sse;

import com.broker.marketdata.config.ExchangeConfig;
import com.broker.marketdata.dto.MarketDataEvent;
import com.broker.marketdata.service.MarketDataProcessor;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.Disposable;
import reactor.util.retry.Retry;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Manages a single SSE connection to the exchange for one ticker.
 * Auto-reconnects with exponential backoff on disconnect (e.g. EC2 shutdown).
 */
@Slf4j
public class SseTickerConnection {

    private final String ticker;
    private final WebClient webClient;
    private final ExchangeConfig config;
    private final MarketDataProcessor processor;
    private final ObjectMapper objectMapper;
    private final AtomicReference<Disposable> subscription = new AtomicReference<>();

    public SseTickerConnection(String ticker, WebClient webClient, ExchangeConfig config,
                                MarketDataProcessor processor, ObjectMapper objectMapper) {
        this.ticker = ticker;
        this.webClient = webClient;
        this.config = config;
        this.processor = processor;
        this.objectMapper = objectMapper;
    }

    public void connect() {
        disconnect(); // clean up any existing connection

        long minDelay = config.getSse().getReconnectDelayMs();
        long maxDelay = config.getSse().getMaxReconnectDelayMs();

        Disposable sub = webClient.get()
                .uri("/market-data/{symbol}", ticker)
                .retrieve()
                .bodyToFlux(new ParameterizedTypeReference<ServerSentEvent<String>>() {})
                .doOnSubscribe(s -> log.info("SSE connecting to {} for ticker {}", config.getBaseUrl(), ticker))
                .doOnError(e -> log.warn("SSE connection error for {}: {}", ticker, e.getMessage()))
                .retryWhen(Retry.backoff(50, Duration.ofMillis(minDelay))
                        .maxBackoff(Duration.ofMillis(maxDelay))
                        .doBeforeRetry(signal -> log.info("SSE reconnecting to {} (attempt {})",
                                ticker, signal.totalRetries() + 1)))
                .subscribe(
                        this::handleEvent,
                        error -> {
                            log.error("SSE stream terminated for {} after retries exhausted", ticker, error);
                            subscription.set(null); // mark as disconnected so manager can reconnect
                        },
                        () -> log.info("SSE stream completed for {}", ticker)
                );

        subscription.set(sub);
    }

    public void disconnect() {
        Disposable sub = subscription.getAndSet(null);
        if (sub != null && !sub.isDisposed()) {
            sub.dispose();
            log.info("SSE disconnected from {}", ticker);
        }
    }

    public boolean isConnected() {
        Disposable sub = subscription.get();
        return sub != null && !sub.isDisposed();
    }

    private void handleEvent(ServerSentEvent<String> sse) {
        String eventName = sse.event();
        String data = sse.data();

        if (data == null || data.isBlank()) return;

        if ("market-data".equals(eventName)) {
            try {
                MarketDataEvent event = objectMapper.readValue(data, MarketDataEvent.class);
                processor.onMarketData(event);
            } catch (Exception e) {
                log.warn("Failed to parse market-data event for {}: {}", ticker, e.getMessage());
            }
        } else if ("market-status".equals(eventName)) {
            log.debug("Market status for {}: {}", ticker, data);
            // market-status events are informational; could be forwarded to frontend later
        }
    }
}
