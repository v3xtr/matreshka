package com.matreshka.authservice.delivery.broker.dto;

/**
 * Событие, которое сервис отправляет в брокер через Outbox.
 */
public sealed interface BrokerEvent permits UserRegisteredEvent, NotificationEvent {
    String aggregateId();
}
