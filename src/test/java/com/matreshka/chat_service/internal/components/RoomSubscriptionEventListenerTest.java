package com.matreshka.chat_service.internal.components;

import com.matreshka.chat_service.internal.repo.InMemoryRoomPresenceRepo;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;
import org.springframework.web.socket.messaging.SessionSubscribeEvent;
import org.springframework.web.socket.messaging.SessionUnsubscribeEvent;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class RoomSubscriptionEventListenerTest {

    private final RoomSubscriptionRegistry registry = new RoomSubscriptionRegistry(new InMemoryRoomPresenceRepo());
    private final RoomSubscriptionEventListener listener = new RoomSubscriptionEventListener(registry);

    private static Message<byte[]> message(StompCommand command, String sessionId, String destination, String user, Map<String, Object> attributes) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(command);
        accessor.setSessionId(sessionId);
        accessor.setSubscriptionId("sub-1");
        accessor.setDestination(destination);
        accessor.setSessionAttributes(attributes);
        if (user != null) {
            accessor.setUser(new UsernamePasswordAuthenticationToken(user, null));
        }
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }

    @Test
    void subscribeToRoomTopicRegistersUser() {
        listener.handleSubscribe(new SessionSubscribeEvent(this, message(StompCommand.SUBSCRIBE, "s1", "/topic/room/r1", "u1", null)));

        assertThat(registry.isUserSubscribedToRoom("r1", "u1")).isTrue();
    }

    @Test
    void subscribeToOtherDestinationOrWithoutUserIsIgnored() {
        listener.handleSubscribe(new SessionSubscribeEvent(this, message(StompCommand.SUBSCRIBE, "s1", "/queue/other", "u1", null)));
        listener.handleSubscribe(new SessionSubscribeEvent(this, message(StompCommand.SUBSCRIBE, "s2", "/topic/room/r1", null, null)));

        assertThat(registry.isUserSubscribedToRoom("other", "u1")).isFalse();
        assertThat(registry.isUserSubscribedToRoom("r1", "u1")).isFalse();
    }

    @Test
    void unsubscribeRemovesSubscription() {
        registry.subscribe("s1", "sub-1", "r1", "u1");

        listener.handleUnsubscribe(new SessionUnsubscribeEvent(this, message(StompCommand.UNSUBSCRIBE, "s1", null, "u1", null)));

        assertThat(registry.isUserSubscribedToRoom("r1", "u1")).isFalse();
    }

    @Test
    void disconnectRemovesOnlyThatSessionFromRooms() {
        registry.subscribe("s1", "sub-1", "r1", "u1");
        registry.subscribe("s1", "room:r2", "r2", "u1");
        registry.subscribe("s2", "sub-1", "r3", "u1");
        Map<String, Object> attributes = new HashMap<>(Map.of("id", "u1"));

        listener.handleDisconnect(new SessionDisconnectEvent(this, message(StompCommand.DISCONNECT, "s1", null, null, attributes), "s1", CloseStatus.NORMAL));

        assertThat(registry.isUserSubscribedToRoom("r1", "u1")).isFalse();
        assertThat(registry.isUserSubscribedToRoom("r2", "u1")).isFalse();
        assertThat(registry.isUserSubscribedToRoom("r3", "u1")).isTrue();
    }
}
