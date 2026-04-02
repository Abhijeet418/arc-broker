package com.broker.wallet.controller;

import com.broker.wallet.dto.WalletResponse;
import com.broker.wallet.dto.WalletTransactionResponse;
import com.broker.wallet.service.WalletService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

/**
 * User-facing endpoints (routed via gateway, JWT userId extracted from header).
 */
@RestController
@RequestMapping("/api/wallet")
@RequiredArgsConstructor
public class WalletController {

    private final WalletService walletService;

    @GetMapping
    public ResponseEntity<Map<String, Object>> getWallet(@RequestHeader("X-User-Id") UUID userId) {
        WalletResponse response = walletService.getWallet(userId);
        return ResponseEntity.ok(Map.of("success", true, "data", response));
    }

    @GetMapping("/transactions")
    public ResponseEntity<Map<String, Object>> getTransactions(
            @RequestHeader("X-User-Id") UUID userId,
            @PageableDefault(size = 20) Pageable pageable) {
        Page<WalletTransactionResponse> page = walletService.getTransactions(userId, pageable);
        return ResponseEntity.ok(Map.of("success", true, "data", page));
    }

    @PostMapping("/topup")
    public ResponseEntity<Map<String, Object>> topUp(
            @RequestHeader("X-User-Id") UUID userId,
            @RequestBody Map<String, Long> body) {
        Long amount = body.get("amount");
        if (amount == null || amount <= 0) {
            return ResponseEntity.badRequest()
                    .body(Map.of("success", false, "error", "amount is required and must be positive"));
        }
        WalletResponse response = walletService.topUp(userId, amount);
        return ResponseEntity.ok(Map.of("success", true, "data", response));
    }

    @PostMapping("/withdraw")
    public ResponseEntity<Map<String, Object>> withdraw(
            @RequestHeader("X-User-Id") UUID userId,
            @RequestBody Map<String, Long> body) {
        Long amount = body.get("amount");
        if (amount == null || amount <= 0) {
            return ResponseEntity.badRequest()
                    .body(Map.of("success", false, "error", "amount is required and must be positive"));
        }
        WalletResponse response = walletService.withdraw(userId, amount);
        return ResponseEntity.ok(Map.of("success", true, "data", response));
    }
}
