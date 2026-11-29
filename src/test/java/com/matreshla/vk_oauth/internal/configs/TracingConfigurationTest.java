package com.matreshla.vk_oauth.internal.configs;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;

class TracingConfigurationTest {

    private static PropertySource<?> properties;

    @BeforeAll
    static void load() throws Exception {
        properties = new YamlPropertySourceLoader().load("app", new ClassPathResource("application.yaml")).getFirst();
    }

    @Test
    void logLinesCarryTraceAndSpanIdsFromMdc() {
        assertThat(properties.getProperty("logging.pattern.correlation").toString())
                .contains("%X{traceId").contains("%X{spanId");
    }

    @Test
    void consumesW3cAndB3AndProducesW3c() {
        assertThat(properties.getProperty("management.tracing.propagation.consume")).hasToString("w3c,b3");
        assertThat(properties.getProperty("management.tracing.propagation.produce")).hasToString("w3c");
    }

    @Test
    void kafkaBinderObservationEnabled() {
        assertThat(properties.getProperty("spring.cloud.stream.kafka.binder.enable-observation")).isEqualTo(true);
    }

    @Test
    void errorResponsesNeverIncludeStackTraces() {
        assertThat(properties.getProperty("server.error.include-stacktrace")).hasToString("never");
    }
}
