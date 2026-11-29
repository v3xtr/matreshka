package com.matreshka.video_converter_worker.internal.configs;

import io.micrometer.tracing.Span;
import io.micrometer.tracing.propagation.Propagator;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.micrometer.tracing.brave.autoconfigure.BraveAutoConfiguration;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class TracingConfigTest {

    private static final String TRACE_ID = "4bf92f3577b34da6a3ce929d0e0e4736";

    private final PropertySource<?> config = load();

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(context -> context.getEnvironment().getPropertySources().addFirst(config))
            .withConfiguration(AutoConfigurations.of(BraveAutoConfiguration.class));

    @Test
    void logPatternCarriesTraceAndSpanIds() {
        assertThat(config.getProperty("logging.pattern.correlation").toString())
                .contains("%X{traceId:-}", "%X{spanId:-}");
    }

    @Test
    void kafkaBinderObservationIsEnabled() {
        assertThat(config.getProperty("spring.cloud.stream.kafka.binder.enable-observation")).isEqualTo(true);
    }

    @Test
    void continuesIncomingW3cTrace() {
        assertContinues(Map.of("traceparent", "00-" + TRACE_ID + "-00f067aa0ba902b7-01"));
    }

    @Test
    void continuesIncomingB3Trace() {
        assertContinues(Map.of("b3", TRACE_ID + "-00f067aa0ba902b7-1"));
    }

    @Test
    void producesW3cHeaders() {
        runner.run(context -> {
            Propagator propagator = context.getBean(Propagator.class);
            Span span = propagator.extract(Map.of("b3", TRACE_ID + "-00f067aa0ba902b7-1"), Map::get).start();
            Map<String, String> outbound = new HashMap<>();
            propagator.inject(span.context(), outbound, Map::put);
            assertThat(outbound).containsKey("traceparent").doesNotContainKeys("b3", "X-B3-TraceId");
            assertThat(propagator.fields()).contains("traceparent");
        });
    }

    private void assertContinues(Map<String, String> headers) {
        runner.run(context -> {
            Span span = context.getBean(Propagator.class).extract(headers, Map::get).start();
            assertThat(span.context().traceId()).isEqualTo(TRACE_ID);
        });
    }

    private static PropertySource<?> load() {
        try {
            List<PropertySource<?>> sources = new YamlPropertySourceLoader()
                    .load("application", new ClassPathResource("application.yaml"));
            return sources.getFirst();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
