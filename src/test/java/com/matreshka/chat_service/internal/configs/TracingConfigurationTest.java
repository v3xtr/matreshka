package com.matreshka.chat_service.internal.configs;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.io.ClassPathResource;

import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

class TracingConfigurationTest {

    private static Properties applicationProperties() {
        YamlPropertiesFactoryBean factory = new YamlPropertiesFactoryBean();
        factory.setResources(new ClassPathResource("application.yaml"));
        return factory.getObject();
    }

    @Test
    void logPatternCarriesTraceAndSpanFromMdc() {
        assertThat(applicationProperties().getProperty("logging.pattern.correlation"))
                .contains("%X{traceId", "%X{spanId");
    }

    @Test
    void tracingAcceptsW3cAndB3AndObservesKafka() {
        Properties properties = applicationProperties();

        assertThat(properties.getProperty("management.tracing.propagation.consume")).isEqualTo("w3c,b3");
        assertThat(properties.getProperty("management.tracing.propagation.produce")).isEqualTo("w3c");
        assertThat(properties.getProperty("management.tracing.sampling.probability")).isEqualTo("1.0");
        assertThat(properties.getProperty("spring.cloud.stream.kafka.binder.enable-observation")).isEqualTo("true");
    }
}
