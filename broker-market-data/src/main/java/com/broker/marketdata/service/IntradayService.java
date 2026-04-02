package com.broker.marketdata.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Stores sampled LTP data in Redis sorted sets for intraday charting.
 * Data is cleared at 09:14 IST (just before market open) each trading day.
 *
 * Redis key: intraday:{TICKER}
 * ZSet score: epoch millis
 * ZSet member: "{price}:{epochMillis}"
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class IntradayService {

    private final StringRedisTemplate redisTemplate;

    private static final String INTRADAY_KEY_PREFIX = "intraday:";
    private static final long SAMPLE_INTERVAL_MS = 2000; // 2 seconds between samples per ticker
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private final Map<String, Long> lastPersisted = new ConcurrentHashMap<>();

    /**
     * Called on every LTP update. Persists to Redis if at least SAMPLE_INTERVAL_MS
     * has elapsed since last persist for this ticker.
     */
    public void recordLtp(String ticker, long price) {
        long now = System.currentTimeMillis();
        Long last = lastPersisted.get(ticker);

        if (last != null && (now - last) < SAMPLE_INTERVAL_MS) {
            return; // throttle: skip this tick
        }

        lastPersisted.put(ticker, now);

        String key = INTRADAY_KEY_PREFIX + ticker;
        String member = price + ":" + now;
        redisTemplate.opsForZSet().add(key, member, now);
    }

    /**
     * Get intraday price data for a ticker.
     * Returns list of {price, timestamp} maps.
     */
    public List<Map<String, Object>> getIntradayData(String ticker) {
        String key = INTRADAY_KEY_PREFIX + ticker;
        Set<ZSetOperations.TypedTuple<String>> entries =
                redisTemplate.opsForZSet().rangeWithScores(key, 0, -1);

        if (entries == null || entries.isEmpty()) {
            return List.of();
        }

        List<Map<String, Object>> result = new ArrayList<>(entries.size());
        for (ZSetOperations.TypedTuple<String> entry : entries) {
            String value = entry.getValue();
            if (value == null) continue;
            String[] parts = value.split(":");
            if (parts.length < 2) continue;

            result.add(Map.of(
                    "price", Long.parseLong(parts[0]),
                    "timestamp", Long.parseLong(parts[1])
            ));
        }
        return result;
    }

    /**
     * Clear intraday data at 09:14 IST Mon-Fri, just before market opens at 09:15.
     */
    @Scheduled(cron = "0 14 9 * * MON-FRI", zone = "Asia/Kolkata")
    public void clearIntradayData() {
        Set<String> keys = redisTemplate.keys(INTRADAY_KEY_PREFIX + "*");
        if (keys != null && !keys.isEmpty()) {
            redisTemplate.delete(keys);
            log.info("Cleared {} intraday keys before market open", keys.size());
        }
        lastPersisted.clear();
    }
}
