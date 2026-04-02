package com.broker.gtt.exception;

import com.broker.gtt.client.OrderClient;
import com.broker.gtt.client.WalletClient;
import com.broker.gtt.service.GttService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@Slf4j
@RestControllerAdvice
public class GttExceptionHandler {

    @ExceptionHandler(GttService.GttNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleNotFound(GttService.GttNotFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("success", false, "error", e.getMessage()));
    }

    @ExceptionHandler(GttService.GttValidationException.class)
    public ResponseEntity<Map<String, Object>> handleValidation(GttService.GttValidationException e) {
        return ResponseEntity.badRequest()
                .body(Map.of("success", false, "error", e.getMessage()));
    }

    @ExceptionHandler(WalletClient.WalletException.class)
    public ResponseEntity<Map<String, Object>> handleWalletError(WalletClient.WalletException e) {
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                .body(Map.of("success", false, "error", "Insufficient funds or wallet error"));
    }

    @ExceptionHandler(OrderClient.OrderServiceException.class)
    public ResponseEntity<Map<String, Object>> handleOrderServiceError(OrderClient.OrderServiceException e) {
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                .body(Map.of("success", false, "error", "Order service unavailable"));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleMethodValidation(MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .map(fe -> fe.getField() + ": " + fe.getDefaultMessage())
                .reduce((a, b) -> a + "; " + b)
                .orElse("Validation failed");
        return ResponseEntity.badRequest()
                .body(Map.of("success", false, "error", message));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleGeneral(Exception e) {
        log.error("Unexpected error in GTT service", e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("success", false, "error", "Internal server error"));
    }
}
