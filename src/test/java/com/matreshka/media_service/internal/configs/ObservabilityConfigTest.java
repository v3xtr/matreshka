package com.matreshka.media_service.internal.configs;

import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;

class ObservabilityConfigTest {

    @Test
    void tracingIsConfiguredForLogsAndPropagation() throws Exception {
        PropertySource<?> yaml = new YamlPropertySourceLoader()
                .load("application", new ClassPathResource("application.yaml")).getFirst();

        assertThat(yaml.getProperty("logging.pattern.correlation").toString())
                .contains("%X{traceId:-}", "%X{spanId:-}");
        assertThat(yaml.getProperty("management.tracing.sampling.probability")).isEqualTo(1.0);
        assertThat(yaml.getProperty("management.tracing.propagation.consume")).isEqualTo("w3c,b3");
        assertThat(yaml.getProperty("management.tracing.propagation.produce")).isEqualTo("w3c");
        assertThat(yaml.getProperty("spring.cloud.stream.kafka.binder.enable-observation")).isEqualTo(true);
        assertThat(yaml.getProperty("management.endpoint.health.probes.enabled")).isEqualTo(true);
    }
}
