package com.matreshka.thumbnail_service;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;

import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

class TracingConfigTest {

    @Test
    void logsCarryTraceContextAndPropagationAcceptsW3cAndB3() throws Exception {
        Properties props = PropertiesLoaderUtils.loadProperties(new ClassPathResource("application.properties"));

        assertThat(props.getProperty("logging.pattern.correlation")).contains("%X{traceId", "%X{spanId");
        assertThat(props.getProperty("management.tracing.propagation.consume")).isEqualTo("w3c,b3");
        assertThat(props.getProperty("management.tracing.propagation.produce")).isEqualTo("w3c");
    }
}
