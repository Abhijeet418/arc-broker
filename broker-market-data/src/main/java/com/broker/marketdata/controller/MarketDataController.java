package com.broker.marketdata.controller;

import com.broker.marketdata.service.ExchangeProxyService;
import com.broker.marketdata.service.IntradayService;
import com.broker.marketdata.sse.SseConnectionManager;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequiredArgsConstructor
public class MarketDataController {

    private final SseConnectionManager connectionManager;
    private final StringRedisTemplate redisTemplate;
    private final ExchangeProxyService exchangeProxy;
    private final IntradayService intradayService;

    @GetMapping("/api/market-data/status")
    public ResponseEntity<Map<String, Object>> getStatus() {
        return ResponseEntity.ok(Map.of(
                "success", true,
                "data", Map.of(
                        "activeConnections", connectionManager.getActiveConnectionCount(),
                        "tickers", connectionManager.getConnectionStatus()
                )
        ));
    }

    @GetMapping("/api/market-data/ltp/{ticker}")
    public ResponseEntity<Map<String, Object>> getLtp(@PathVariable String ticker) {
        String ltp = redisTemplate.opsForValue().get("ltp:" + ticker.toUpperCase());
        if (ltp == null) {
            return ResponseEntity.ok(Map.of("success", true, "data",
                    Map.of("ticker", ticker.toUpperCase(), "ltp", (Object) "unavailable")));
        }
        return ResponseEntity.ok(Map.of("success", true, "data",
                Map.of("ticker", ticker.toUpperCase(), "ltp", Long.parseLong(ltp))));
    }

    @GetMapping("/api/market-data/ltp")
    public ResponseEntity<Map<String, Object>> getBulkLtp(
            @RequestParam(required = false) List<String> tickers) {
        Map<String, Object> ltpMap = new LinkedHashMap<>();
        if (tickers != null && !tickers.isEmpty()) {
            for (String t : tickers) {
                String key = t.trim().toUpperCase();
                String val = redisTemplate.opsForValue().get("ltp:" + key);
                ltpMap.put(key, val != null ? Long.parseLong(val) : null);
            }
        } else {
            // Return all cached LTPs
            Set<String> keys = redisTemplate.keys("ltp:*");
            if (keys != null) {
                for (String key : keys) {
                    String ticker = key.substring(4); // strip "ltp:"
                    String val = redisTemplate.opsForValue().get(key);
                    ltpMap.put(ticker, val != null ? Long.parseLong(val) : null);
                }
            }
        }
        return ResponseEntity.ok(Map.of("success", true, "data", ltpMap));
    }

    @GetMapping("/api/market-data/tickers")
    public ResponseEntity<Map<String, Object>> getTickers() {
        return ResponseEntity.ok(exchangeProxy.getTickers());
    }

    @GetMapping("/api/market-data/tickers/{symbol}")
    public ResponseEntity<Map<String, Object>> getTicker(@PathVariable String symbol) {
        return ResponseEntity.ok(exchangeProxy.getTicker(symbol.toUpperCase()));
    }

    @GetMapping("/api/market-data/tickers/{symbol}/candles")
    public ResponseEntity<Map<String, Object>> getCandles(
            @PathVariable String symbol,
            @RequestParam(defaultValue = "1d") String resolution,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to) {
        return ResponseEntity.ok(exchangeProxy.getCandles(symbol.toUpperCase(), resolution, from, to));
    }

    @GetMapping("/api/market-data/tickers/{symbol}/orderbook")
    public ResponseEntity<Map<String, Object>> getOrderbook(
            @PathVariable String symbol,
            @RequestParam(defaultValue = "20") int depth) {
        return ResponseEntity.ok(exchangeProxy.getOrderbook(symbol.toUpperCase(), depth));
    }

    @GetMapping("/api/market-data/tickers/{symbol}/trades")
    public ResponseEntity<Map<String, Object>> getRecentTrades(
            @PathVariable String symbol,
            @RequestParam(defaultValue = "50") int limit) {
        return ResponseEntity.ok(exchangeProxy.getRecentTrades(symbol.toUpperCase(), Math.min(limit, 500)));
    }

    @GetMapping("/api/market-data/market-status")
    public ResponseEntity<Map<String, Object>> getMarketStatus() {
        return ResponseEntity.ok(exchangeProxy.getMarketStatus());
    }

    @GetMapping("/api/market-data/intraday/{symbol}")
    public ResponseEntity<Map<String, Object>> getIntradayData(@PathVariable String symbol) {
        return ResponseEntity.ok(Map.of(
                "success", true,
                "data", intradayService.getIntradayData(symbol.toUpperCase())
        ));
    }

    @GetMapping("/api/market-data/search")
    public ResponseEntity<Map<String, Object>> searchTickers(@RequestParam String q) {
        return ResponseEntity.ok(Map.of(
                "success", true,
                "data", exchangeProxy.searchTickers(q)
        ));
    }
}
