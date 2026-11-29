package com.matreshka.feed_service.delivery.broker;

import com.matreshka.feed_service.delivery.broker.dto.MediaDeleteEvent;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.stream.function.StreamBridge;

import java.util.UUID;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class BrokerProducerTest {

    @Test
    void publishMediaDeletedSendsEventThroughStreamBridge() {
        StreamBridge streamBridge = mock(StreamBridge.class);
        MediaDeleteEvent event = new MediaDeleteEvent(UUID.randomUUID(), "k");

        new BrokerProducer(streamBridge).publishMediaDeleted(event);

        verify(streamBridge).send("mediaDeleted-out-0", event);
    }
}
