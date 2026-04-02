package com.broker.notification.dto;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
public class NotificationResponse {

    private UUID notificationId;
    private String type;
    private String title;
    private String body;
    private UUID referenceId;
    private boolean read;
    private Instant createdAt;
}
