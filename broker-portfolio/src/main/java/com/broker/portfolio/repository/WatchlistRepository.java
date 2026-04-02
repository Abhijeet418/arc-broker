package com.broker.portfolio.repository;

import com.broker.portfolio.model.Watchlist;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WatchlistRepository extends JpaRepository<Watchlist, UUID> {

    List<Watchlist> findByUserIdOrderByCreatedAtDesc(UUID userId);

    Optional<Watchlist> findByWatchlistIdAndUserId(UUID watchlistId, UUID userId);

    boolean existsByUserIdAndName(UUID userId, String name);

    long countByUserId(UUID userId);
}
