package com.matreshka.thumbnail_service;

import io.micrometer.tracing.Span;
import io.micrometer.tracing.propagation.Propagator;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.micrometer.tracing.brave.autoconfigure.BraveAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class TracingConfigTest {

    private static final String TRACE_ID = "4bf92f3577b34da6a3ce929d0e0e4736";

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withPropertyValues(
                    "management.tracing.propagation.consume=w3c,b3",
                    "management.tracing.propagation.produce=w3c")
            .withConfiguration(AutoConfigurations.of(BraveAutoConfiguration.class));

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
        });
    }

    private void assertContinues(Map<String, String> headers) {
        runner.run(context -> {
            Span span = context.getBean(Propagator.class).extract(headers, Map::get).start();
            assertThat(span.context().traceId()).isEqualTo(TRACE_ID);
        });
    }
}
