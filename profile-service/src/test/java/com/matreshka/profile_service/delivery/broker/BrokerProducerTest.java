package com.matreshka.profile_service.delivery.broker;

import com.matreshka.profile_service.delivery.broker.dto.UserUpdatedEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cloud.stream.function.StreamBridge;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BrokerProducerTest {

    @Mock
    private StreamBridge streamBridge;

    @InjectMocks
    private BrokerProducer brokerProducer;

    private final UserUpdatedEvent event = new UserUpdatedEvent("u1", "a.png", "Ivan", "4.5");

    @Test
    void publishesToUpdatedUserBinding() {
        when(streamBridge.send("updatedUser-out-0", event)).thenReturn(true);

        brokerProducer.publishUpdatedUser(event);

        verify(streamBridge).send("updatedUser-out-0", event);
    }

    @Test
    void failedSendDoesNotThrow() {
        when(streamBridge.send("updatedUser-out-0", event)).thenReturn(false);

        assertThatCode(() -> brokerProducer.publishUpdatedUser(event)).doesNotThrowAnyException();
    }
}
