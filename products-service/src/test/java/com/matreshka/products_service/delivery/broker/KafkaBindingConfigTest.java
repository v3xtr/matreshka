package com.matreshka.products_service.delivery.broker;

import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.util.Arrays;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

class KafkaBindingConfigTest {

    private PropertySource<?> config() throws IOException {
        return new YamlPropertySourceLoader().load("app", new ClassPathResource("application.yaml")).get(0);
    }

    @Test
    void everyFunctionInDefinitionIsAConsumerBeanWithADestination() throws IOException {
        PropertySource<?> config = config();
        String[] functions = String.valueOf(config.getProperty("spring.cloud.function.definition")).split(";");

        assertThat(functions).allSatisfy(function -> {
            assertThat(Arrays.stream(BrokerConsumer.class.getMethods())
                    .anyMatch(m -> m.getName().equals(function) && m.getReturnType() == Consumer.class)).isTrue();
            assertThat(config.getProperty("spring.cloud.stream.bindings." + function + "-in-0.destination")).isNotNull();
        });
    }

    @Test
    void mediaDeleteConsumesMediaDeletedTopic() throws IOException {
        assertThat(config().getProperty("spring.cloud.stream.bindings.mediaDelete-in-0.destination")).isEqualTo("media.deleted");
    }

    @Test
    void noGlobalKafkaValueDeserializerOverridesStreamConversion() throws IOException {
        assertThat(config().getProperty("spring.kafka.consumer.value-deserializer")).isNull();
    }
}
