package com.matreshka.notification_service.delivery.broker;

import com.matreshka.notification_service.application.port.INotificationService;
import com.matreshka.notification_service.delivery.broker.port.IBrokerConsumer;
import com.matreshka.notification_service.internal.models.AuthNotificationEvent;
import com.matreshka.notification_service.internal.models.ChatNotificationEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Service;

import java.util.function.Consumer;

@Service
@RequiredArgsConstructor
@Slf4j
public class BrokerConsumer implements IBrokerConsumer {

    private final INotificationService notificationService;

    @Bean
    public Consumer<ChatNotificationEvent> consumeChatMessages() {
        return event -> {
            log.info("[Notification Service consumeChatMessages]: Received chat notification {} for user {}", event.id(), event.receiverId());
            notificationService.saveNotification(event);
            notificationService.sendPush(event.senderId(), event.receiverId(), event.message());
        };
    }

    @Bean
    public Consumer<AuthNotificationEvent> consumeAuthMessage(){
        return event -> {
            log.info("[Notification Service consumeAuthMessage]: Received notification {} for user {}", event.id(), event.receiverId());
            notificationService.saveNotification(event);
        };
    }
}