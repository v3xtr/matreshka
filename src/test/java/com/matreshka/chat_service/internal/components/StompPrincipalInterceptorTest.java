package com.matreshka.chat_service.internal.components;

import com.matreshka.chat_service.application.port.IChatService;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.access.AccessDeniedException;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class StompPrincipalInterceptorTest {

    private final IChatService chatService = mock(IChatService.class);
    private final StompPrincipalInterceptor interceptor = new StompPrincipalInterceptor(chatService);

    private static Message<byte[]> message(StompCommand command, String userId) {
        return message(command, userId, null);
    }

    private static Message<byte[]> message(StompCommand command, String userId, String destination) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(command);
        Map<String, Object> attributes = new HashMap<>();
        if (userId != null) {
            attributes.put("id", userId);
        }
        accessor.setSessionAttributes(attributes);
        if (destination != null) {
            accessor.setDestination(destination);
        }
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
    void connectWithoutUserIdIsRejected() {
        assertThatThrownBy(() -> interceptor.preSend(message(StompCommand.CONNECT, null), null))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessage("Требуется авторизация");
    }

    @Test
    void nonConnectFramesAreUntouched() {
        Message<?> result = interceptor.preSend(message(StompCommand.SEND, "u1"), null);

        assertThat(accessor(result).getUser()).isNull();
    }

    @Test
    void participantCanSubscribeToRoomTopic() {
        when(chatService.isParticipant("a:b", "a")).thenReturn(true);

        Message<?> result = interceptor.preSend(message(StompCommand.SUBSCRIBE, "a", "/topic/room/a:b"), null);

        assertThat(result).isNotNull();
    }

    @Test
    void nonParticipantCannotSubscribeToRoomTopic() {
        when(chatService.isParticipant("a:b", "c")).thenReturn(false);

        assertThatThrownBy(() -> interceptor.preSend(message(StompCommand.SUBSCRIBE, "c", "/topic/room/a:b"), null))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessage("Доступ запрещён");
    }

    @Test
    void subscribeToUserQueueDoesNotCheckRooms() {
        interceptor.preSend(message(StompCommand.SUBSCRIBE, "a", "/user/queue/errors"), null);

        verifyNoInteractions(chatService);
    }
}
