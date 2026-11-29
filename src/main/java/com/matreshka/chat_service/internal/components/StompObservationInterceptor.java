package com.matreshka.chat_service.internal.components;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageHandler;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.annotation.support.SimpAnnotationMethodMessageHandler;
import org.springframework.messaging.support.ExecutorChannelInterceptor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class StompObservationInterceptor implements ExecutorChannelInterceptor {

    private final ObservationRegistry observationRegistry;
    private final ThreadLocal<Observation.Scope> currentScope = new ThreadLocal<>();

    @Override
    public Message<?> beforeHandle(Message<?> message, MessageChannel channel, MessageHandler handler) {
        if (handler instanceof SimpAnnotationMethodMessageHandler) {
            Observation observation = Observation.createNotStarted("stomp.inbound", observationRegistry)
                    .contextualName("stomp " + SimpMessageHeaderAccessor.getMessageType(message.getHeaders()))
                    .start();
            currentScope.set(observation.openScope());
        }
        return message;
    }

    @Override
    public void afterMessageHandled(Message<?> message, MessageChannel channel, MessageHandler handler, Exception ex) {
        Observation.Scope scope = currentScope.get();
        if (scope == null) {
            return;
        }
        currentScope.remove();
        Observation observation = scope.getCurrentObservation();
        scope.close();
        if (ex != null) {
            observation.error(ex);
        }
        observation.stop();
    }
}
