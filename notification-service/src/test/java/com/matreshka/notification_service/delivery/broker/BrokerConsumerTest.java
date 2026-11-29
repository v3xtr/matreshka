package com.matreshka.notification_service.delivery.broker;

import com.matreshka.notification_service.application.port.INotificationService;
import com.matreshka.notification_service.internal.models.AuthNotificationEvent;
import com.matreshka.notification_service.internal.models.ChatNotificationEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class BrokerConsumerTest {

    @Mock
    private INotificationService notificationService;
    @InjectMocks
    private BrokerConsumer brokerConsumer;

    @Test
    void chatMessageIsSavedThenPushed() {
        ChatNotificationEvent event = new ChatNotificationEvent("1", "u2", "u1", "r", "hi", false, LocalDateTime.now());

        brokerConsumer.consumeChatMessages().accept(event);

        InOrder order = inOrder(notificationService);
        order.verify(notificationService).saveNotification(event);
        order.verify(notificationService).sendPush("u2", "u1", "hi");
    }

    @Test
    void authMessageIsSavedWithoutPush() {
        AuthNotificationEvent event = new AuthNotificationEvent("1", "u1", "welcome", LocalDateTime.now(), null);

        brokerConsumer.consumeAuthMessage().accept(event);

        verify(notificationService).saveNotification(event);
        verify(notificationService, never()).sendPush(anyString(), anyString(), anyString());
    }
}
