package com.broker.wallet.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.serializer.DeserializationException;
import org.springframework.util.backoff.FixedBackOff;

/**
 * Kafka consumer error handling: skip poison pills (deserialization failures)
 * instead of blocking the consumer in an infinite retry loop.
 */
@Slf4j
@Configuration
public class KafkaConfig {

    @Bean
    public DefaultErrorHandler kafkaErrorHandler() {
        DefaultErrorHandler handler = new DefaultErrorHandler(
                (record, exception) -> {
                    log.error("Kafka message permanently failed — skipping. topic={} partition={} offset={} key={}",
                            record.topic(), record.partition(), record.offset(), record.key(), exception);
                },
                new FixedBackOff(0L, 0L) // no retries for non-retryable exceptions
        );
        // Deserialization errors are not retryable — skip immediately
        handler.addNotRetryableExceptions(DeserializationException.class);
        return handler;
    }
}
