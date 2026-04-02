package com.broker.gtt.consumer;

import com.broker.gtt.dto.LtpEvent;
import com.broker.gtt.engine.GttTriggerEngine;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class LtpEventConsumer {

    private final GttTriggerEngine triggerEngine;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = "ltp.events", groupId = "gtt-service")
    public void onLtpEvent(String message) {
        LtpEvent event;
        try {
            event = objectMapper.readValue(message, LtpEvent.class);
        } catch (JsonProcessingException e) {
            log.error("Failed to deserialize LTP event: {}", message, e);
            return;
        }

        try {
            triggerEngine.evaluate(event.getTicker(), event.getLtp());
        } catch (Exception e) {
            log.error("Failed to evaluate GTT triggers: ticker={} ltp={}",
                    event.getTicker(), event.getLtp(), e);
        }
    }
}
