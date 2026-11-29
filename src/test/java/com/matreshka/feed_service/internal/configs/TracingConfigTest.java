package com.matreshka.feed_service.internal.configs;

import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;

class TracingConfigTest {

    @Test
    void logsCarryTraceContextAndPropagationAcceptsW3cAndB3() throws Exception {
        PropertySource<?> yml = new YamlPropertySourceLoader()
                .load("application", new ClassPathResource("application.yml")).getFirst();

        assertThat(String.valueOf(yml.getProperty("logging.pattern.correlation")))
                .contains("%X{traceId", "%X{spanId");
        assertThat(String.valueOf(yml.getProperty("management.tracing.propagation.type"))).isEqualTo("w3c,b3");
        assertThat(yml.getProperty("spring.cloud.stream.kafka.binder.enable-observation")).isEqualTo(true);
    }
}
