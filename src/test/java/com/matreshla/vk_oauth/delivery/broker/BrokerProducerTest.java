package com.matreshla.vk_oauth.delivery.broker;

import com.matreshla.vk_oauth.delivery.broker.dto.UserRegisteredEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cloud.stream.function.StreamBridge;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BrokerProducerTest {

    private final UserRegisteredEvent event = new UserRegisteredEvent("1", "Ivan", null, null, null, null, null, null, "VK", null);

    @Mock
    private StreamBridge streamBridge;

    @InjectMocks
    private BrokerProducer producer;

    @Test
    void sendsEventToOutputBinding() {
        when(streamBridge.send("outputMappingFunc-out-0", event)).thenReturn(true);

        assertThatCode(() -> producer.produce(event)).doesNotThrowAnyException();
    }

    @Test
    void throwsWhenBrokerRejectsMessage() {
        when(streamBridge.send("outputMappingFunc-out-0", event)).thenReturn(false);

        assertThatThrownBy(() -> producer.produce(event)).isInstanceOf(RuntimeException.class);
    }
}
