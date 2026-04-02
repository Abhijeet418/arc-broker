package com.broker.portfolio.controller;

import com.broker.portfolio.dto.AddTickersRequest;
import com.broker.portfolio.dto.CreateWatchlistRequest;
import com.broker.portfolio.dto.WatchlistDetailResponse;
import com.broker.portfolio.dto.WatchlistResponse;
import com.broker.portfolio.service.WatchlistService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/watchlists")
@RequiredArgsConstructor
public class WatchlistController {

    private final WatchlistService watchlistService;

    @PostMapping
    public ResponseEntity<Map<String, Object>> createWatchlist(
            @RequestHeader("X-User-Id") UUID userId,
            @Valid @RequestBody CreateWatchlistRequest request) {
        WatchlistResponse wl = watchlistService.createWatchlist(userId, request.getName().trim());
        return ResponseEntity.ok(Map.of("success", true, "data", wl));
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> getWatchlists(
            @RequestHeader("X-User-Id") UUID userId) {
        List<WatchlistResponse> watchlists = watchlistService.getUserWatchlists(userId);
        return ResponseEntity.ok(Map.of("success", true, "data", watchlists));
    }

    @GetMapping("/{watchlistId}")
    public ResponseEntity<Map<String, Object>> getWatchlistDetail(
            @RequestHeader("X-User-Id") UUID userId,
            @PathVariable UUID watchlistId) {
        WatchlistDetailResponse detail = watchlistService.getWatchlistDetail(userId, watchlistId);
        return ResponseEntity.ok(Map.of("success", true, "data", detail));
    }

    @PutMapping("/{watchlistId}")
    public ResponseEntity<Map<String, Object>> renameWatchlist(
            @RequestHeader("X-User-Id") UUID userId,
            @PathVariable UUID watchlistId,
            @Valid @RequestBody CreateWatchlistRequest request) {
        WatchlistResponse wl = watchlistService.renameWatchlist(userId, watchlistId, request.getName().trim());
        return ResponseEntity.ok(Map.of("success", true, "data", wl));
    }

    @DeleteMapping("/{watchlistId}")
    public ResponseEntity<Map<String, Object>> deleteWatchlist(
            @RequestHeader("X-User-Id") UUID userId,
            @PathVariable UUID watchlistId) {
        watchlistService.deleteWatchlist(userId, watchlistId);
        return ResponseEntity.ok(Map.of("success", true, "message", "Watchlist deleted"));
    }

    @PostMapping("/{watchlistId}/tickers")
    public ResponseEntity<Map<String, Object>> addTickers(
            @RequestHeader("X-User-Id") UUID userId,
            @PathVariable UUID watchlistId,
            @Valid @RequestBody AddTickersRequest request) {
        WatchlistDetailResponse detail = watchlistService.addTickers(userId, watchlistId, request.getTickers());
        return ResponseEntity.ok(Map.of("success", true, "data", detail));
    }

    @DeleteMapping("/{watchlistId}/tickers/{ticker}")
    public ResponseEntity<Map<String, Object>> removeTicker(
            @RequestHeader("X-User-Id") UUID userId,
            @PathVariable UUID watchlistId,
            @PathVariable String ticker) {
        watchlistService.removeTicker(userId, watchlistId, ticker);
        return ResponseEntity.ok(Map.of("success", true, "message", "Ticker removed"));
    }
}
