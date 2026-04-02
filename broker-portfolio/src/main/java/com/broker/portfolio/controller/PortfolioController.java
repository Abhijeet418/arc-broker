package com.broker.portfolio.controller;

import com.broker.portfolio.dto.PortfolioSummaryResponse;
import com.broker.portfolio.dto.PositionResponse;
import com.broker.portfolio.service.PortfolioService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/portfolio")
@RequiredArgsConstructor
public class PortfolioController {

    private final PortfolioService portfolioService;

    @GetMapping
    public ResponseEntity<Map<String, Object>> getPortfolio(
            @RequestHeader("X-User-Id") UUID userId,
            @RequestParam(defaultValue = "true") boolean activeOnly) {
        PortfolioSummaryResponse summary = portfolioService.getPortfolio(userId, activeOnly);
        return ResponseEntity.ok(Map.of("success", true, "data", summary));
    }

    @GetMapping("/{ticker}")
    public ResponseEntity<Map<String, Object>> getPosition(
            @RequestHeader("X-User-Id") UUID userId,
            @PathVariable String ticker) {
        PositionResponse position = portfolioService.getPosition(userId, ticker);
        return ResponseEntity.ok(Map.of("success", true, "data", position));
    }
}
