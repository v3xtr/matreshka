package com.matreshka.authservice.delivery.broker.dto;

import java.time.LocalDateTime;

public record NotificationEvent(
        String id,
        String receiverId,
        String message,
        LocalDateTime createdAt
) {
}
