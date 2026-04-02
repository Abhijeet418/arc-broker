package com.broker.order.service;

import com.broker.order.config.BrokerConfig;
import com.broker.order.model.Outbox;
import com.broker.order.repository.OutboxRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Polls the outbox table for PENDING messages and publishes them to Kafka.
 * Uses SELECT ... FOR UPDATE SKIP LOCKED to safely run across multiple instances.
 * Ensures at-least-once delivery (consumers must be idempotent).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OutboxRelay {

    private final OutboxRepository outboxRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final BrokerConfig brokerConfig;

    @Scheduled(fixedDelayString = "${broker.outbox.poll-interval-ms:500}")
    @Transactional
    public void pollAndPublish() {
        List<Outbox> batch = outboxRepository.findPendingBatch(brokerConfig.getOutbox().getBatchSize());
        if (batch.isEmpty()) return;

        for (Outbox entry : batch) {
            try {
                kafkaTemplate.send(entry.getTopic(), entry.getPartitionKey(), entry.getPayload()).get();
                outboxRepository.markPublished(entry.getOutboxId());
            } catch (Exception e) {
                log.error("Failed to publish outbox entry {} to topic {}", entry.getOutboxId(), entry.getTopic(), e);
                // Transaction will roll back the lock, entry stays PENDING for next poll
                return;
            }
        }
    }
}
