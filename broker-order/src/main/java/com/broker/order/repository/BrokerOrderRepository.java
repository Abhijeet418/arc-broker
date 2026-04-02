package com.broker.order.repository;

import com.broker.order.model.BrokerOrder;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface BrokerOrderRepository extends JpaRepository<BrokerOrder, UUID> {

    Optional<BrokerOrder> findByExchangeOrderId(UUID exchangeOrderId);

    Optional<BrokerOrder> findByBrokerOrderIdAndUserId(UUID brokerOrderId, UUID userId);

    Page<BrokerOrder> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);

    Page<BrokerOrder> findByUserIdAndStatusInOrderByCreatedAtDesc(UUID userId, java.util.List<String> statuses, Pageable pageable);

    Page<BrokerOrder> findByUserIdAndTickerOrderByCreatedAtDesc(UUID userId, String ticker, Pageable pageable);

    Page<BrokerOrder> findByUserIdAndStatusInAndTickerOrderByCreatedAtDesc(UUID userId, java.util.List<String> statuses, String ticker, Pageable pageable);

    java.util.List<BrokerOrder> findByStatusIn(java.util.List<String> statuses);

    java.util.List<BrokerOrder> findByStatusAndTicker(String status, String ticker);
}
