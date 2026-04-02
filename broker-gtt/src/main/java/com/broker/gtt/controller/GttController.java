package com.broker.gtt.controller;

import com.broker.gtt.dto.CreateGttRequest;
import com.broker.gtt.dto.GttResponse;
import com.broker.gtt.service.GttService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/gtt")
@RequiredArgsConstructor
public class GttController {

    private final GttService gttService;

    @PostMapping
    public ResponseEntity<Map<String, Object>> createGtt(
            @RequestHeader("X-User-Id") UUID userId,
            @Valid @RequestBody CreateGttRequest request) {
        GttResponse response = gttService.createGtt(userId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Map.of("success", true, "data", response));
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> getUserGtts(
            @RequestHeader("X-User-Id") UUID userId,
            @RequestParam(required = false) String status,
            @PageableDefault(size = 20) Pageable pageable) {
        Page<GttResponse> gtts = gttService.getUserGtts(userId, status, pageable);
        return ResponseEntity.ok(Map.of("success", true, "data", gtts));
    }

    @GetMapping("/{gttId}")
    public ResponseEntity<Map<String, Object>> getGtt(
            @RequestHeader("X-User-Id") UUID userId,
            @PathVariable UUID gttId) {
        GttResponse response = gttService.getGtt(userId, gttId);
        return ResponseEntity.ok(Map.of("success", true, "data", response));
    }

    @DeleteMapping("/{gttId}")
    public ResponseEntity<Map<String, Object>> cancelGtt(
            @RequestHeader("X-User-Id") UUID userId,
            @PathVariable UUID gttId) {
        GttResponse response = gttService.cancelGtt(userId, gttId);
        return ResponseEntity.ok(Map.of("success", true, "data", response));
    }

    /** Internal endpoint: cascade-cancel all GTTs linked to a parent order */
    @DeleteMapping("/internal/by-parent/{parentOrderId}")
    public ResponseEntity<Map<String, Object>> cancelByParentOrder(
            @PathVariable UUID parentOrderId) {
        int cancelled = gttService.cancelByParentOrder(parentOrderId);
        return ResponseEntity.ok(Map.of("success", true, "cancelled", cancelled));
    }
}
