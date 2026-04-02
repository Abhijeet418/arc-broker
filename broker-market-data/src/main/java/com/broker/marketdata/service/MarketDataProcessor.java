package com.broker.marketdata.service;

import com.broker.marketdata.dto.LtpEvent;
import com.broker.marketdata.dto.MarketDataEvent;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

/**
 * Central processor for incoming market data events from exchange SSE.
 * Fan-out to: Redis (LTP cache), Kafka (ltp.events), WebSocket STOMP (/topic/market/{symbol}).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MarketDataProcessor {

    private final StringRedisTemplate redisTemplate;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final SimpMessagingTemplate messagingTemplate;
    private final ObjectMapper objectMapper;
    private final IntradayService intradayService;

    private static final String LTP_KEY_PREFIX = "ltp:";
    private static final String LTP_TOPIC = "ltp.events";

    public void onMarketData(MarketDataEvent event) {
        if (event.getLtp() == null || event.getTicker() == null) return;

        String ticker = event.getTicker();
        long ltp = event.getLtp();

        // 1. Update Redis LTP cache
        redisTemplate.opsForValue().set(LTP_KEY_PREFIX + ticker, String.valueOf(ltp));

        // 1b. Record intraday snapshot for charting
        intradayService.recordLtp(ticker, ltp);

        // 2. Build LTP event
        LtpEvent ltpEvent = LtpEvent.builder()
                .ticker(ticker)
                .ltp(ltp)
                .bestBid(event.getBestBid())
                .bestAsk(event.getBestAsk())
                .volume(event.getVolume())
                .timestamp(System.currentTimeMillis())
                .build();

        // 3. Publish to Kafka for downstream services (gtt, portfolio, notification)
        try {
            String payload = objectMapper.writeValueAsString(ltpEvent);
            kafkaTemplate.send(LTP_TOPIC, ticker, payload);
        } catch (JsonProcessingException e) {
            log.error("Failed to serialize LTP event for {}", ticker, e);
        }

        // 4. Broadcast to WebSocket STOMP subscribers
        messagingTemplate.convertAndSend("/topic/market/" + ticker, ltpEvent);
    }
}
