package com.matreshka.authservice.delivery.broker.dto;

public sealed interface BrokerEvent permits UserRegisteredEvent, NotificationEvent {
    String aggregateId();
}
