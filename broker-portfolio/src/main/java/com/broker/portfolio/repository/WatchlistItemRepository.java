package com.broker.portfolio.repository;

import com.broker.portfolio.model.WatchlistItem;
import com.broker.portfolio.model.WatchlistItemId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface WatchlistItemRepository extends JpaRepository<WatchlistItem, WatchlistItemId> {

    List<WatchlistItem> findByWatchlistIdOrderByAddedAtAsc(UUID watchlistId);

    void deleteByWatchlistIdAndTicker(UUID watchlistId, String ticker);

    long countByWatchlistId(UUID watchlistId);
}
