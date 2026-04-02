package com.broker.order.repository;

import com.broker.order.model.ProcessedWebhook;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ProcessedWebhookRepository extends JpaRepository<ProcessedWebhook, UUID> {

    boolean existsByTradeId(UUID tradeId);
}
