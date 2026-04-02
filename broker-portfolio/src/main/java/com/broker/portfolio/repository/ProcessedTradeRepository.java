package com.broker.portfolio.repository;

import com.broker.portfolio.model.ProcessedTrade;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ProcessedTradeRepository extends JpaRepository<ProcessedTrade, UUID> {

    boolean existsByTradeId(UUID tradeId);
}
