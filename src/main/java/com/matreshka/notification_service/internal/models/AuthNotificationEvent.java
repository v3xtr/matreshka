package com.matreshka.notification_service.internal.models;

import java.time.LocalDateTime;

public record AuthNotificationEvent(
        String id,
        String receiverId,
        String message,
        LocalDateTime createdAt,
        String senderId
) {
    public static final String SYSTEM_SENDER_ID = "system";
    public static final String SYSTEM_TITLE = "Уведомление";
}
