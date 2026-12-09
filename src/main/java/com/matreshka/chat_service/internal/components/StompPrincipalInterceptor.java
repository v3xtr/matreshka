package com.matreshka.chat_service.internal.components;

import com.matreshka.chat_service.application.port.IChatService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.Map;

/**
 * Authenticates and authorizes STOMP frames.
 * CONNECT is rejected unless the handshake found a valid access token. SUBSCRIBE to a room
 * topic is allowed only for that room's participants, so nobody can listen to someone else's chat.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StompPrincipalInterceptor implements ChannelInterceptor {

    private static final String ROOM_TOPIC_PREFIX = "/topic/room/";

    private final IChatService chatService;

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);

        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }

        String userId = userIdOf(accessor);

        if (StompCommand.CONNECT.equals(accessor.getCommand())) {
            if (userId == null) {
                log.warn("STOMP CONNECT rejected: no authenticated user in session");
                throw new AccessDeniedException("Требуется авторизация");
            }
            accessor.setUser(new UsernamePasswordAuthenticationToken(userId, null, Collections.emptyList()));
        }

        if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
            String destination = accessor.getDestination();
            if (destination != null && destination.startsWith(ROOM_TOPIC_PREFIX)) {
                String roomId = destination.substring(ROOM_TOPIC_PREFIX.length());
                if (!chatService.isParticipant(roomId, userId)) {
                    log.warn("STOMP SUBSCRIBE rejected: user {} is not a participant of room {}", userId, roomId);
                    throw new AccessDeniedException("Доступ запрещён");
                }
            }
        }

        return message;
    }

    private static String userIdOf(StompHeaderAccessor accessor) {
        Map<String, Object> attributes = accessor.getSessionAttributes();
        Object userId = attributes != null ? attributes.get("id") : null;
        return userId instanceof String id ? id : null;
    }
}
