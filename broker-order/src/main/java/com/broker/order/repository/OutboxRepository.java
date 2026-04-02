package com.broker.order.repository;

import com.broker.order.model.Outbox;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

public interface OutboxRepository extends JpaRepository<Outbox, UUID> {

    @Query(value = "SELECT * FROM outbox WHERE status = 'PENDING' ORDER BY created_at LIMIT :limit FOR UPDATE SKIP LOCKED",
           nativeQuery = true)
    List<Outbox> findPendingBatch(int limit);

    @Modifying
    @Transactional
    @Query("UPDATE Outbox o SET o.status = 'PUBLISHED' WHERE o.outboxId = :id")
    void markPublished(UUID id);

    @Query(value = "SELECT EXISTS(SELECT 1 FROM outbox WHERE partition_key = :partitionKey AND payload::text LIKE '%' || :fragment || '%')",
           nativeQuery = true)
    boolean existsByPartitionKeyAndPayloadContaining(String partitionKey, String fragment);
}
