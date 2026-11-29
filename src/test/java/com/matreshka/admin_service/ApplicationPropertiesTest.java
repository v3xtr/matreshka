package com.matreshka.admin_service;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;

import java.io.IOException;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

class ApplicationPropertiesTest {

    private final Properties properties = PropertiesLoaderUtils.loadProperties(new ClassPathResource("application.properties"));

    ApplicationPropertiesTest() throws IOException {
    }

    @Test
    void logLinesCarryTraceAndSpanIdsFromMdc() {
        assertThat(properties.getProperty("logging.pattern.correlation")).contains("%X{traceId", "%X{spanId");
    }

    @Test
    void tracingContinuesW3cAndB3TracesFromGateway() {
        assertThat(properties.getProperty("management.tracing.propagation.consume")).isEqualTo("w3c,b3");
        assertThat(properties.getProperty("management.tracing.propagation.produce")).isEqualTo("w3c");
        assertThat(properties.getProperty("management.tracing.sampling.probability")).isEqualTo("1.0");
    }

    @Test
    void kafkaObservationIsEnabled() {
        assertThat(properties.getProperty("spring.cloud.stream.kafka.binder.enable-observation")).isEqualTo("true");
    }
}
