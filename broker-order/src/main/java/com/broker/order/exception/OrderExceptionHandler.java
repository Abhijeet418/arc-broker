package com.broker.order.exception;

import com.broker.order.client.ExchangeClient;
import com.broker.order.client.WalletClient;
import com.broker.order.service.OrderSagaOrchestrator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@Slf4j
@RestControllerAdvice
public class OrderExceptionHandler {

    @ExceptionHandler(OrderSagaOrchestrator.OrderRejectedException.class)
    public ResponseEntity<Map<String, Object>> handleOrderRejected(OrderSagaOrchestrator.OrderRejectedException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("success", false, "error", e.getMessage()));
    }

    @ExceptionHandler(OrderSagaOrchestrator.OrderNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleOrderNotFound(OrderSagaOrchestrator.OrderNotFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("success", false, "error", e.getMessage()));
    }

    @ExceptionHandler(OrderSagaOrchestrator.ExchangeOfflineException.class)
    public ResponseEntity<Map<String, Object>> handleExchangeOffline(OrderSagaOrchestrator.ExchangeOfflineException e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(Map.of("success", false, "error", e.getMessage(),
                        "code", "EXCHANGE_OFFLINE"));
    }

    @ExceptionHandler(ExchangeClient.ExchangeException.class)
    public ResponseEntity<Map<String, Object>> handleExchangeError(ExchangeClient.ExchangeException e) {
        log.error("Exchange communication error", e);
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                .body(Map.of("success", false, "error", "Exchange unavailable"));
    }

    @ExceptionHandler(WalletClient.WalletException.class)
    public ResponseEntity<Map<String, Object>> handleWalletError(WalletClient.WalletException e) {
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                .body(Map.of("success", false, "error", "Insufficient funds or wallet error"));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .map(fe -> fe.getField() + ": " + fe.getDefaultMessage())
                .reduce((a, b) -> a + "; " + b)
                .orElse("Validation failed");
        return ResponseEntity.badRequest()
                .body(Map.of("success", false, "error", message));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleGeneral(Exception e) {
        log.error("Unexpected error in order service", e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("success", false, "error", "Internal server error"));
    }

    @ExceptionHandler(org.springframework.orm.ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<Map<String, Object>> handleOptimisticLock(
            org.springframework.orm.ObjectOptimisticLockingFailureException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("success", false, "error", "Concurrent order modification. Please retry."));
    }
}
