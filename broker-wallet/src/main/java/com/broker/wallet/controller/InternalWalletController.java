package com.broker.wallet.controller;

import com.broker.wallet.dto.LockFundsRequest;
import com.broker.wallet.dto.UnlockFundsRequest;
import com.broker.wallet.dto.WalletResponse;
import com.broker.wallet.service.WalletService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

/**
 * Internal endpoints called by other services (broker-order saga, broker-auth on register).
 * NOT routed through the gateway — accessed via Docker service DNS.
 */
@RestController
@RequestMapping("/internal/wallet")
@RequiredArgsConstructor
public class InternalWalletController {

    private final WalletService walletService;

    @PostMapping("/create")
    public ResponseEntity<Map<String, Object>> createWallet(@RequestBody Map<String, UUID> body) {
        UUID userId = body.get("userId");
        if (userId == null) {
            return ResponseEntity.badRequest()
                    .body(Map.of("success", false, "error", "userId is required"));
        }
        WalletResponse response = walletService.createWallet(userId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Map.of("success", true, "data", response));
    }

    @PostMapping("/lock")
    public ResponseEntity<Map<String, Object>> lockFunds(@Valid @RequestBody LockFundsRequest request) {
        WalletResponse response = walletService.lockFunds(request);
        return ResponseEntity.ok(Map.of("success", true, "data", response));
    }

    @PostMapping("/unlock")
    public ResponseEntity<Map<String, Object>> unlockFunds(@Valid @RequestBody UnlockFundsRequest request) {
        WalletResponse response = walletService.unlockFunds(request);
        return ResponseEntity.ok(Map.of("success", true, "data", response));
    }
}
