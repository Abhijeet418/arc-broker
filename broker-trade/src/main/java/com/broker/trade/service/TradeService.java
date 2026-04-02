package com.broker.trade.service;

import com.broker.trade.dto.TradeResponse;
import com.broker.trade.model.Trade;
import com.broker.trade.repository.TradeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TradeService {

    private final TradeRepository tradeRepository;

    public Page<TradeResponse> getUserTrades(UUID userId, Pageable pageable) {
        return tradeRepository.findByUserIdOrderByTradedAtDesc(userId, pageable)
                .map(this::toResponse);
    }

    public Page<TradeResponse> getUserTradesByTicker(UUID userId, String ticker, Pageable pageable) {
        return tradeRepository.findByUserIdAndTickerOrderByTradedAtDesc(userId, ticker, pageable)
                .map(this::toResponse);
    }

    public List<TradeResponse> getTradesByOrderAndUser(UUID brokerOrderId, UUID userId) {
        return tradeRepository.findByBrokerOrderIdAndUserIdOrderByTradedAtDesc(brokerOrderId, userId)
                .stream().map(this::toResponse).toList();
    }

    private TradeResponse toResponse(Trade trade) {
        return TradeResponse.builder()
                .tradeId(trade.getTradeId())
                .brokerOrderId(trade.getBrokerOrderId())
                .ticker(trade.getTicker())
                .side(trade.getSide())
                .price(trade.getPrice())
                .qty(trade.getQty())
                .tradedAt(trade.getTradedAt())
                .build();
    }
}
