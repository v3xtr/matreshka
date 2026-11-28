package com.matreshka.authservice.delivery.broker;

import com.matreshka.authservice.delivery.broker.dto.BrokerEvent;
import com.matreshka.authservice.delivery.broker.dto.NotificationEvent;
import com.matreshka.authservice.delivery.broker.dto.UserRegisteredEvent;

import java.util.Arrays;

/**
 * Связывает тип события, запись в Outbox и биндинг Spring Cloud Stream.
 */
public enum OutboxTopic {

    USER_CREATED("user.created", "outputMappingFunc-out-0", UserRegisteredEvent.class),
    AUTH_NOTIFICATION("auth-notifications-topic", "outputNotificationFunc-out-0", NotificationEvent.class);

    private final String topic;
    private final String binding;
    private final Class<? extends BrokerEvent> payloadType;

    OutboxTopic(String topic, String binding, Class<? extends BrokerEvent> payloadType) {
        this.topic = topic;
        this.binding = binding;
        this.payloadType = payloadType;
    }

    public String topic() {
        return topic;
    }

    public String binding() {
        return binding;
    }

    public Class<? extends BrokerEvent> payloadType() {
        return payloadType;
    }

    public static OutboxTopic of(BrokerEvent event) {
        return switch (event) {
            case UserRegisteredEvent ignored -> USER_CREATED;
            case NotificationEvent ignored -> AUTH_NOTIFICATION;
        };
    }

    public static OutboxTopic byTopic(String topic) {
        return Arrays.stream(values())
                .filter(outboxTopic -> outboxTopic.topic.equals(topic))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Неизвестный топик Outbox: " + topic));
    }
}
