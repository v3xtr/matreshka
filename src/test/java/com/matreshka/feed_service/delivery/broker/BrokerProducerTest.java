package com.matreshka.feed_service.delivery.broker;

import com.matreshka.feed_service.delivery.broker.dto.MediaDeleteEvent;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.cloud.stream.function.StreamBridge;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class BrokerProducerTest {

    @Test
    void publishMediaDeletedSendsEventThroughConfiguredBinding() {
        StreamBridge streamBridge = mock(StreamBridge.class);
        MediaDeleteEvent event = new MediaDeleteEvent(UUID.randomUUID(), "k");

        new BrokerProducer(streamBridge).publishMediaDeleted(event);

        verify(streamBridge).send("mediaDelete-out-0", event);
    }

    @Test
    void mediaDeleteProducerAndConsumerShareTheMediaDeletedTopic() throws Exception {
        PropertySource<?> yml = new YamlPropertySourceLoader()
                .load("application", new ClassPathResource("application.yml")).getFirst();

        assertThat(yml.getProperty("spring.cloud.stream.bindings.mediaDelete-out-0.destination")).isEqualTo("media.deleted");
        assertThat(yml.getProperty("spring.cloud.stream.bindings.mediaDelete-in-0.destination")).isEqualTo("media.deleted");
    }
}
