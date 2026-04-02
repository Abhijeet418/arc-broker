package com.broker.gtt.repository;

import com.broker.gtt.model.entity.GttOrder;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GttOrderRepository extends JpaRepository<GttOrder, UUID> {

    Page<GttOrder> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);

    Page<GttOrder> findByUserIdAndStatusOrderByCreatedAtDesc(UUID userId, String status, Pageable pageable);

    Optional<GttOrder> findByGttIdAndUserId(UUID gttId, UUID userId);

    List<GttOrder> findByStatusAndTicker(String status, String ticker);

    List<GttOrder> findByStatus(String status);

    @Modifying
    @Query("UPDATE GttOrder g SET g.status = 'PENDING', g.updatedAt = CURRENT_TIMESTAMP " +
           "WHERE g.status = 'TRIGGERING' AND g.updatedAt < :cutoff")
    int resetStuckTriggeringOrders(Instant cutoff);

    List<GttOrder> findByParentOrderIdAndStatus(UUID parentOrderId, String status);

    @Query("SELECT g FROM GttOrder g WHERE g.status = 'CANCELLED' AND g.lockedAmount > 0 AND g.side = 'BUY'")
    List<GttOrder> findCancelledWithLockedFunds();
}
