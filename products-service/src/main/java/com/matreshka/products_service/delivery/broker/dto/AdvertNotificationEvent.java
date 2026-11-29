package com.matreshka.products_service.delivery.broker.dto;

import java.time.LocalDateTime;

public record AdvertNotificationEvent(
        String id,
        String receiverId,
        String message,
        LocalDateTime createdAt
) {
}
