package com.matreshka.notification_service.internal.models;

import java.time.LocalDateTime;

public record AuthNotificationEvent(
        String id,
        String receiverId,
        String message,
        LocalDateTime createdAt
) {
}
