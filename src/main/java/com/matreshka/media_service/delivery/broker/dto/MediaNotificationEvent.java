package com.matreshka.media_service.delivery.broker.dto;

import java.time.LocalDateTime;

public record MediaNotificationEvent(
        String id,
        String receiverId,
        String message,
        LocalDateTime createdAt
) {
}
