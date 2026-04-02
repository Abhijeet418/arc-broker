package com.broker.trade.repository;

import com.broker.trade.model.Trade;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TradeRepository extends JpaRepository<Trade, UUID> {

    Optional<Trade> findByExchangeTradeId(UUID exchangeTradeId);

    Page<Trade> findByUserIdOrderByTradedAtDesc(UUID userId, Pageable pageable);

    Page<Trade> findByUserIdAndTickerOrderByTradedAtDesc(UUID userId, String ticker, Pageable pageable);

    List<Trade> findByBrokerOrderIdOrderByTradedAtDesc(UUID brokerOrderId);

    List<Trade> findByBrokerOrderIdAndUserIdOrderByTradedAtDesc(UUID brokerOrderId, UUID userId);
}
