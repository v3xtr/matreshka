package com.matreshka.authservice.internal.components;

import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.propagation.Propagator;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * Carries the trace across the transactional outbox. The outbox worker publishes from a
 * scheduler thread, so without this every outbox event would start a new, unrelated trace.
 * The request's W3C traceparent is stored with the outbox row and restored on publish.
 */
@Component
public class OutboxTraceContext {

    private static final String TRACEPARENT = "traceparent";

    private final Tracer tracer;
    private final Propagator propagator;

    public OutboxTraceContext(Tracer tracer, Propagator propagator) {
        this.tracer = tracer;
        this.propagator = propagator;
    }

    /** W3C traceparent of the current span, or null when no trace is active. */
    public String currentTraceParent() {
        Span span = tracer.currentSpan();
        if (span == null) {
            return null;
        }
        Map<String, String> carrier = new HashMap<>();
        propagator.inject(span.context(), carrier, (map, key, value) -> map.put(key, value));
        return carrier.get(TRACEPARENT);
    }

    /** Runs the action in a span that continues the stored trace (a new trace if none was stored). */
    public void runInTrace(String traceParent, String spanName, Runnable action) {
        Span span = traceParent == null
                ? tracer.nextSpan().name(spanName).start()
                : propagator.extract(Map.of(TRACEPARENT, traceParent), Map::get).name(spanName).start();
        try (Tracer.SpanInScope ignored = tracer.withSpan(span)) {
            action.run();
        } catch (RuntimeException e) {
            span.error(e);
            throw e;
        } finally {
            span.end();
        }
    }
}
