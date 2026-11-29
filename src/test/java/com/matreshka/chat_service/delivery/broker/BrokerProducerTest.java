package com.matreshka.chat_service.delivery.broker;

import com.matreshka.chat_service.delivery.broker.dto.NotificationEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cloud.stream.function.StreamBridge;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BrokerProducerTest {

    private final NotificationEvent event = new NotificationEvent("m1", "a", "b", "a:b", "hi", false, LocalDateTime.now());

    @Mock
    private StreamBridge streamBridge;
    @InjectMocks
    private BrokerProducer brokerProducer;

    @Test
    void publishNotificationSendsToChatMessagesBinding() {
        when(streamBridge.send("chatMessages-out-0", event)).thenReturn(true);

        assertThatCode(() -> brokerProducer.publishNotification(event)).doesNotThrowAnyException();
    }

    @Test
    void publishNotificationThrowsWhenSendFails() {
        when(streamBridge.send("chatMessages-out-0", event)).thenReturn(false);

        assertThatThrownBy(() -> brokerProducer.publishNotification(event)).isInstanceOf(RuntimeException.class);
    }
}
