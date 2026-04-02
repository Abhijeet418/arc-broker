package com.broker.notification.controller;

import com.broker.notification.dto.NotificationResponse;
import com.broker.notification.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;

    @GetMapping
    public ResponseEntity<Map<String, Object>> getNotifications(
            @RequestHeader("X-User-Id") UUID userId,
            @PageableDefault(size = 20) Pageable pageable) {
        Page<NotificationResponse> notifications = notificationService.getUserNotifications(userId, pageable);
        return ResponseEntity.ok(Map.of("success", true, "data", notifications));
    }

    @GetMapping("/unread")
    public ResponseEntity<Map<String, Object>> getUnread(
            @RequestHeader("X-User-Id") UUID userId) {
        List<NotificationResponse> unread = notificationService.getUnreadNotifications(userId);
        return ResponseEntity.ok(Map.of("success", true, "data", unread));
    }

    @GetMapping("/unread/count")
    public ResponseEntity<Map<String, Object>> getUnreadCount(
            @RequestHeader("X-User-Id") UUID userId) {
        long count = notificationService.getUnreadCount(userId);
        return ResponseEntity.ok(Map.of("success", true, "data", Map.of("count", count)));
    }

    @PatchMapping("/{notificationId}/read")
    public ResponseEntity<Map<String, Object>> markRead(
            @RequestHeader("X-User-Id") UUID userId,
            @PathVariable UUID notificationId) {
        notificationService.markRead(userId, notificationId);
        return ResponseEntity.ok(Map.of("success", true));
    }

    @PatchMapping("/read-all")
    public ResponseEntity<Map<String, Object>> markAllRead(
            @RequestHeader("X-User-Id") UUID userId) {
        notificationService.markAllRead(userId);
        return ResponseEntity.ok(Map.of("success", true));
    }
}
