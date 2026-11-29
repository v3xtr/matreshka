package com.matreshka.authservice.delivery.broker;

import com.matreshka.authservice.delivery.broker.dto.UserRegisteredEvent;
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

    private static final UserRegisteredEvent EVENT = UserRegisteredEvent.ofEmailRegistration("1", "a@b.c", "Ivan", "+7");

    @Mock
    private StreamBridge streamBridge;

    @InjectMocks
    private BrokerProducer producer;

    @Test
    void sendsEventToItsBinding() {
        when(streamBridge.send("outputMappingFunc-out-0", EVENT)).thenReturn(true);

        assertThatCode(() -> producer.produce(EVENT)).doesNotThrowAnyException();
    }

    @Test
    void failsWhenBindingRejectsEvent() {
        when(streamBridge.send("outputMappingFunc-out-0", EVENT)).thenReturn(false);

        assertThatThrownBy(() -> producer.produce(EVENT)).isInstanceOf(RuntimeException.class);
    }
}
