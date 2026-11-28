package com.matreshka.authservice.delivery.broker.dto;

import java.time.LocalDateTime;

public record NotificationEvent(
        String id,
        String receiverId,
        String message,
        LocalDateTime createdAt
) implements BrokerEvent {

    @Override
    public String aggregateId() {
        return receiverId;
    }
}
