package com.broker.portfolio.service;

import com.broker.portfolio.dto.WatchlistDetailResponse;
import com.broker.portfolio.dto.WatchlistResponse;
import com.broker.portfolio.model.Watchlist;
import com.broker.portfolio.model.WatchlistItem;
import com.broker.portfolio.model.WatchlistItemId;
import com.broker.portfolio.repository.WatchlistItemRepository;
import com.broker.portfolio.repository.WatchlistRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class WatchlistService {

    private final WatchlistRepository watchlistRepository;
    private final WatchlistItemRepository itemRepository;
    private final StringRedisTemplate redisTemplate;

    private static final String LTP_KEY_PREFIX = "ltp:";
    private static final int MAX_WATCHLISTS = 10;
    private static final int MAX_ITEMS_PER_WATCHLIST = 50;

    @Transactional
    public WatchlistResponse createWatchlist(UUID userId, String name) {
        if (watchlistRepository.countByUserId(userId) >= MAX_WATCHLISTS) {
            throw new IllegalArgumentException("Maximum " + MAX_WATCHLISTS + " watchlists allowed");
        }
        if (watchlistRepository.existsByUserIdAndName(userId, name)) {
            throw new IllegalArgumentException("Watchlist '" + name + "' already exists");
        }

        Watchlist wl = Watchlist.builder()
                .watchlistId(UUID.randomUUID())
                .userId(userId)
                .name(name)
                .build();
        watchlistRepository.save(wl);
        return toSummaryResponse(wl, 0);
    }

    public List<WatchlistResponse> getUserWatchlists(UUID userId) {
        List<Watchlist> watchlists = watchlistRepository.findByUserIdOrderByCreatedAtDesc(userId);
        return watchlists.stream()
                .map(wl -> {
                    long count = itemRepository.countByWatchlistId(wl.getWatchlistId());
                    return toSummaryResponse(wl, (int) count);
                })
                .collect(Collectors.toList());
    }

    public WatchlistDetailResponse getWatchlistDetail(UUID userId, UUID watchlistId) {
        Watchlist wl = findOwnedWatchlist(userId, watchlistId);
        List<WatchlistItem> items = itemRepository.findByWatchlistIdOrderByAddedAtAsc(watchlistId);

        List<WatchlistDetailResponse.TickerEntry> entries = items.stream()
                .map(item -> WatchlistDetailResponse.TickerEntry.builder()
                        .ticker(item.getTicker())
                        .ltp(getLtp(item.getTicker()))
                        .addedAt(item.getAddedAt())
                        .build())
                .collect(Collectors.toList());

        return WatchlistDetailResponse.builder()
                .watchlistId(wl.getWatchlistId())
                .name(wl.getName())
                .tickers(entries)
                .createdAt(wl.getCreatedAt())
                .build();
    }

    @Transactional
    public WatchlistResponse renameWatchlist(UUID userId, UUID watchlistId, String newName) {
        Watchlist wl = findOwnedWatchlist(userId, watchlistId);
        if (!wl.getName().equals(newName) && watchlistRepository.existsByUserIdAndName(userId, newName)) {
            throw new IllegalArgumentException("Watchlist '" + newName + "' already exists");
        }
        wl.setName(newName);
        watchlistRepository.save(wl);
        long count = itemRepository.countByWatchlistId(watchlistId);
        return toSummaryResponse(wl, (int) count);
    }

    @Transactional
    public void deleteWatchlist(UUID userId, UUID watchlistId) {
        Watchlist wl = findOwnedWatchlist(userId, watchlistId);
        watchlistRepository.delete(wl);
    }

    @Transactional
    public WatchlistDetailResponse addTickers(UUID userId, UUID watchlistId, List<String> tickers) {
        findOwnedWatchlist(userId, watchlistId);
        long currentCount = itemRepository.countByWatchlistId(watchlistId);

        List<String> normalized = tickers.stream()
                .map(String::toUpperCase)
                .distinct()
                .collect(Collectors.toList());

        if (currentCount + normalized.size() > MAX_ITEMS_PER_WATCHLIST) {
            throw new IllegalArgumentException("Maximum " + MAX_ITEMS_PER_WATCHLIST + " tickers per watchlist");
        }

        for (String ticker : normalized) {
            WatchlistItemId id = new WatchlistItemId(watchlistId, ticker);
            if (!itemRepository.existsById(id)) {
                itemRepository.save(WatchlistItem.builder()
                        .watchlistId(watchlistId)
                        .ticker(ticker)
                        .build());
            }
        }

        return getWatchlistDetail(userId, watchlistId);
    }

    @Transactional
    public void removeTicker(UUID userId, UUID watchlistId, String ticker) {
        findOwnedWatchlist(userId, watchlistId);
        itemRepository.deleteByWatchlistIdAndTicker(watchlistId, ticker.toUpperCase());
    }

    // ─── Helpers ───

    private Watchlist findOwnedWatchlist(UUID userId, UUID watchlistId) {
        return watchlistRepository.findByWatchlistIdAndUserId(watchlistId, userId)
                .orElseThrow(() -> new IllegalArgumentException("Watchlist not found"));
    }

    private WatchlistResponse toSummaryResponse(Watchlist wl, int itemCount) {
        return WatchlistResponse.builder()
                .watchlistId(wl.getWatchlistId())
                .name(wl.getName())
                .tickerCount(itemCount)
                .createdAt(wl.getCreatedAt())
                .build();
    }

    private Long getLtp(String ticker) {
        String value = redisTemplate.opsForValue().get(LTP_KEY_PREFIX + ticker);
        if (value == null) return null;
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
