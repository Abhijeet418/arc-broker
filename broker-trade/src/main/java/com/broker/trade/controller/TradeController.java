package com.broker.trade.controller;

import com.broker.trade.dto.TradeResponse;
import com.broker.trade.service.TradeService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/trades")
@RequiredArgsConstructor
public class TradeController {

    private final TradeService tradeService;

    @GetMapping
    public ResponseEntity<Map<String, Object>> getUserTrades(
            @RequestHeader("X-User-Id") UUID userId,
            @RequestParam(required = false) String ticker,
            @PageableDefault(size = 20) Pageable pageable) {
        Page<TradeResponse> trades;
        if (ticker != null && !ticker.isBlank()) {
            trades = tradeService.getUserTradesByTicker(userId, ticker.toUpperCase(), pageable);
        } else {
            trades = tradeService.getUserTrades(userId, pageable);
        }
        return ResponseEntity.ok(Map.of("success", true, "data", trades));
    }

    @GetMapping("/order/{brokerOrderId}")
    public ResponseEntity<Map<String, Object>> getTradesByOrder(
            @RequestHeader("X-User-Id") UUID userId,
            @PathVariable UUID brokerOrderId) {
        List<TradeResponse> trades = tradeService.getTradesByOrderAndUser(brokerOrderId, userId);
        return ResponseEntity.ok(Map.of("success", true, "data", trades));
    }
}
