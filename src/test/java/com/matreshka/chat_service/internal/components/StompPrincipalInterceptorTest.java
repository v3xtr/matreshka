package com.matreshka.chat_service.internal.components;

import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class StompPrincipalInterceptorTest {

    private final StompPrincipalInterceptor interceptor = new StompPrincipalInterceptor();

    private static Message<byte[]> message(StompCommand command, String userId) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(command);
        Map<String, Object> attributes = new HashMap<>();
        if (userId != null) {
            attributes.put("id", userId);
        }
        accessor.setSessionAttributes(attributes);
        accessor.setLeaveMutable(true);
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }

    private static StompHeaderAccessor accessor(Message<?> message) {
        return StompHeaderAccessor.wrap(message);
    }

    @Test
    void connectSetsPrincipalFromHandshakeUserId() {
        Message<?> result = interceptor.preSend(message(StompCommand.CONNECT, "u1"), null);

        assertThat(accessor(result).getUser()).isNotNull();
        assertThat(accessor(result).getUser().getName()).isEqualTo("u1");
    }

    @Test
    void connectWithoutUserIdLeavesPrincipalEmpty() {
        Message<?> result = interceptor.preSend(message(StompCommand.CONNECT, null), null);

        assertThat(accessor(result).getUser()).isNull();
    }

    @Test
    void nonConnectFramesAreUntouched() {
        Message<?> result = interceptor.preSend(message(StompCommand.SEND, "u1"), null);

        assertThat(accessor(result).getUser()).isNull();
    }
}
