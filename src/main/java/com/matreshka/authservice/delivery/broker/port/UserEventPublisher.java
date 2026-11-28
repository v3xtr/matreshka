package com.matreshka.authservice.delivery.broker.port;

import com.matreshka.authservice.delivery.broker.dto.NotificationEvent;
import com.matreshka.authservice.delivery.broker.dto.UserRegisteredEvent;

public interface UserEventPublisher {
    void produce(UserRegisteredEvent userDto);
    void produce(NotificationEvent notificationEvent);
}
