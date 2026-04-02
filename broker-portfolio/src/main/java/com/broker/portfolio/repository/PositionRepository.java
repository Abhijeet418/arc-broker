package com.broker.portfolio.repository;

import com.broker.portfolio.model.Position;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PositionRepository extends JpaRepository<Position, UUID> {

    Optional<Position> findByUserIdAndTicker(UUID userId, String ticker);

    List<Position> findByUserIdOrderByTickerAsc(UUID userId);

    List<Position> findByUserIdAndQtyGreaterThanOrderByTickerAsc(UUID userId, long minQty);
}
