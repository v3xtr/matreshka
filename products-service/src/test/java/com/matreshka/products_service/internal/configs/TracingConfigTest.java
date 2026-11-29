package com.matreshka.products_service.internal.configs;

import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;

class TracingConfigTest {

    private PropertySource<?> config() throws IOException {
        return new YamlPropertySourceLoader().load("app", new ClassPathResource("application.yaml")).get(0);
    }

    @Test
    void logLinesCarryTraceAndSpanIds() throws IOException {
        assertThat(String.valueOf(config().getProperty("logging.pattern.correlation")))
                .contains("%X{traceId", "%X{spanId");
    }

    @Test
    void acceptsW3cAndB3AndObservesKafka() throws IOException {
        PropertySource<?> config = config();
        assertThat(config.getProperty("management.tracing.propagation.consume")).isEqualTo("w3c,b3");
        assertThat(config.getProperty("management.tracing.propagation.produce")).isEqualTo("w3c");
        assertThat(config.getProperty("management.tracing.sampling.probability")).isEqualTo(1.0);
        assertThat(config.getProperty("spring.cloud.stream.kafka.binder.enable-observation")).isEqualTo(true);
    }
}
