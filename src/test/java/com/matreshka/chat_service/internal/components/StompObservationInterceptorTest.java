package com.matreshka.chat_service.internal.components;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationHandler;
import io.micrometer.observation.ObservationRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageHandler;
import org.springframework.messaging.simp.annotation.support.SimpAnnotationMethodMessageHandler;
import org.springframework.messaging.support.MessageBuilder;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class StompObservationInterceptorTest {

    private final ObservationRegistry registry = ObservationRegistry.create();
    private final List<Observation.Context> stopped = new ArrayList<>();
    private final StompObservationInterceptor interceptor = new StompObservationInterceptor(registry);
    private final Message<String> message = MessageBuilder.withPayload("hi").build();

    @BeforeEach
    void setUp() {
        registry.observationConfig().observationHandler(new ObservationHandler<>() {
            @Override
            public void onStop(Observation.Context context) {
                stopped.add(context);
            }

            @Override
            public boolean supportsContext(Observation.Context context) {
                return true;
            }
        });
    }

    @Test
    void annotatedHandlerRunsInsideObservationScope() {
        MessageHandler handler = mock(SimpAnnotationMethodMessageHandler.class);

        interceptor.beforeHandle(message, null, handler);
        assertThat(registry.getCurrentObservation()).isNotNull();

        interceptor.afterMessageHandled(message, null, handler, null);
        assertThat(registry.getCurrentObservation()).isNull();
        assertThat(stopped).singleElement().satisfies(context -> assertThat(context.getName()).isEqualTo("stomp.inbound"));
    }

    @Test
    void handlerErrorIsRecorded() {
        MessageHandler handler = mock(SimpAnnotationMethodMessageHandler.class);
        RuntimeException error = new RuntimeException("boom");

        interceptor.beforeHandle(message, null, handler);
        interceptor.afterMessageHandled(message, null, handler, error);

        assertThat(stopped).singleElement().satisfies(context -> assertThat(context.getError()).isSameAs(error));
    }

    @Test
    void otherHandlersAreNotObserved() {
        MessageHandler handler = mock(MessageHandler.class);

        interceptor.beforeHandle(message, null, handler);
        assertThat(registry.getCurrentObservation()).isNull();

        interceptor.afterMessageHandled(message, null, handler, null);
        assertThat(stopped).isEmpty();
    }
}
