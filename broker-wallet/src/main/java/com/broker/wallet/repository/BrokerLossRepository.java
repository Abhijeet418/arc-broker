package com.broker.wallet.repository;

import com.broker.wallet.model.BrokerLoss;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface BrokerLossRepository extends JpaRepository<BrokerLoss, UUID> {
}
