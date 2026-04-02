package com.broker.order.controller;

import com.broker.order.dto.OrderResponse;
import com.broker.order.dto.PlaceOrderRequest;
import com.broker.order.service.OrderSagaOrchestrator;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderSagaOrchestrator sagaOrchestrator;

    @PostMapping
    public ResponseEntity<Map<String, Object>> placeOrder(
            @RequestHeader("X-User-Id") UUID userId,
            @Valid @RequestBody PlaceOrderRequest request) {
        OrderResponse response = sagaOrchestrator.placeOrder(userId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Map.of("success", true, "data", response));
    }

    @GetMapping("/{brokerOrderId}")
    public ResponseEntity<Map<String, Object>> getOrder(
            @RequestHeader("X-User-Id") UUID userId,
            @PathVariable UUID brokerOrderId) {
        OrderResponse response = sagaOrchestrator.getOrder(userId, brokerOrderId);
        return ResponseEntity.ok(Map.of("success", true, "data", response));
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> getUserOrders(
            @RequestHeader("X-User-Id") UUID userId,
            @RequestParam(required = false) List<String> status,
            @RequestParam(required = false) String ticker,
            @PageableDefault(size = 20) Pageable pageable) {
        Page<OrderResponse> orders = sagaOrchestrator.getUserOrders(userId, status, ticker, pageable);
        return ResponseEntity.ok(Map.of("success", true, "data", orders));
    }

    @DeleteMapping("/{brokerOrderId}")
    public ResponseEntity<Map<String, Object>> cancelOrder(
            @RequestHeader("X-User-Id") UUID userId,
            @PathVariable UUID brokerOrderId) {
        OrderResponse response = sagaOrchestrator.cancelOrder(userId, brokerOrderId);
        return ResponseEntity.ok(Map.of("success", true, "data", response));
    }
}
