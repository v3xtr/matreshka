package com.matreshka.chat_service.internal.components;

import com.matreshka.chat_service.application.port.IChatService;
import com.matreshka.chat_service.internal.domain.RoomIds;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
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
public class StompPrincipalInterceptor implements ChannelInterceptor {

    private final IChatService chatService;

    // @Lazy breaks a startup cycle: the WebSocket broker config (which needs this interceptor) is created
    // while ChatService's Mongo repositories are still initializing. The proxy resolves on first use.
    public StompPrincipalInterceptor(@Lazy IChatService chatService) {
        this.chatService = chatService;
    }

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
            String roomId = RoomIds.fromTopic(accessor.getDestination());
            if (roomId != null && !chatService.isParticipant(roomId, userId)) {
                log.warn("STOMP SUBSCRIBE rejected: user {} is not a participant of room {}", userId, roomId);
                throw new AccessDeniedException("Доступ запрещён");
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
