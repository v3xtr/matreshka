package com.matreshka.products_service.delivery.broker;

import com.matreshka.products_service.delivery.broker.dto.AdvertNotificationEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cloud.stream.function.StreamBridge;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BrokerProducerTest {

    @Mock StreamBridge streamBridge;
    @InjectMocks BrokerProducer producer;

    private final AdvertNotificationEvent event = new AdvertNotificationEvent("1", "user-1", "msg", LocalDateTime.now());

    @Test
    void publishesAdvertNotificationToItsBinding() {
        when(streamBridge.send("advertNotification-out-0", event)).thenReturn(true);

        producer.publishAdvertNotification(event);

        verify(streamBridge).send("advertNotification-out-0", event);
    }

    @Test
    void publishesMediaDeleteToItsBinding() {
        when(streamBridge.send("mediaDelete-out-0", "key.mp4")).thenReturn(true);

        producer.publishDeleteAdvertEvent("key.mp4");

        verify(streamBridge).send("mediaDelete-out-0", "key.mp4");
    }

    @Test
    void failedSendDoesNotThrow() {
        when(streamBridge.send("advertNotification-out-0", event)).thenReturn(false);

        assertThatNoException().isThrownBy(() -> producer.publishAdvertNotification(event));
    }
}
