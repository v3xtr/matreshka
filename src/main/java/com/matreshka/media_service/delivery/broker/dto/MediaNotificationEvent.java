package com.matreshka.media_service.delivery.broker.dto;

import java.time.LocalDateTime;

/** User notification, same contract as the other producers of auth-notifications-topic. */
public record MediaNotificationEvent(
        String id,
        String receiverId,
        String message,
        LocalDateTime createdAt
) {
}
