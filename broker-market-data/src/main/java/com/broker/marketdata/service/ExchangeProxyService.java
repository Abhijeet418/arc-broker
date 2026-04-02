package com.broker.marketdata.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ExchangeProxyService {

    private final WebClient exchangeWebClient;

    public Map<String, Object> getTickers() {
        return fetchFromExchange("/tickers");
    }

    public Map<String, Object> getTicker(String symbol) {
        return fetchFromExchange("/tickers/" + symbol);
    }

    public Map<String, Object> getOrderbook(String symbol, int depth) {
        return fetchFromExchange("/tickers/" + symbol + "/orderbook?depth=" + depth);
    }

    public Map<String, Object> getCandles(String symbol, String resolution, String from, String to) {
        StringBuilder uri = new StringBuilder("/tickers/" + symbol + "/candles?resolution=" + resolution);
        if (from != null) uri.append("&from=").append(from);
        if (to != null) uri.append("&to=").append(to);
        return fetchFromExchange(uri.toString());
    }

    public Map<String, Object> getMarketStatus() {
        return fetchFromExchange("/market-status");
    }

    public Map<String, Object> getRecentTrades(String symbol, int limit) {
        return fetchFromExchange("/tickers/" + symbol + "/trades?limit=" + limit);
    }

    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> searchTickers(String query) {
        Map<String, Object> response = getTickers();
        if (response == null || !Boolean.TRUE.equals(response.get("success"))) {
            return List.of();
        }
        Object data = response.get("data");
        if (!(data instanceof List)) return List.of();

        List<Map<String, Object>> tickers = (List<Map<String, Object>>) data;
        String q = query.toLowerCase();
        return tickers.stream()
                .filter(t -> {
                    String symbol = String.valueOf(t.getOrDefault("symbol", "")).toLowerCase();
                    String name = String.valueOf(t.getOrDefault("name", "")).toLowerCase();
                    return symbol.contains(q) || name.contains(q);
                })
                .collect(Collectors.toList());
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> fetchFromExchange(String uri) {
        try {
            return exchangeWebClient.get()
                    .uri(uri)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block(java.time.Duration.ofSeconds(10));
        } catch (WebClientResponseException e) {
            log.warn("Exchange returned error for {}: {} {}", uri, e.getStatusCode(), e.getResponseBodyAsString());
            return Map.of("success", false, "error", "Exchange returned " + e.getStatusCode());
        } catch (Exception e) {
            log.warn("Failed to fetch from exchange {}: {}", uri, e.getMessage());
            return Map.of("success", false, "error", "Exchange unavailable");
        }
    }
}
