package com.matreshka.chat_service.delivery.socket;

import com.matreshka.chat_service.internal.repo.InMemoryRoomPresenceRepo;
import com.matreshka.chat_service.application.port.IChatService;
import com.matreshka.chat_service.delivery.broker.BrokerProducer;
import com.matreshka.chat_service.delivery.broker.dto.NotificationEvent;
import com.matreshka.chat_service.delivery.http.dto.MessageResponseDTO;
import com.matreshka.chat_service.delivery.http.dto.SendMessageRequestDTO;
import com.matreshka.chat_service.internal.components.RoomSubscriptionRegistry;
import com.matreshka.chat_service.internal.infrastructure.mapper.IChatMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatSocketTest {

    private final SendMessageRequestDTO request = new SendMessageRequestDTO("a", "hi");
    private final NotificationEvent event = new NotificationEvent("m1", "a", "b", "a:b", "hi", false, LocalDateTime.now());
    private final MessageResponseDTO response = new MessageResponseDTO("m1", "a", "a:b", "hi", false, event.createdAt());

    @Mock
    private IChatService chatService;
    @Mock
    private SimpMessagingTemplate messagingTemplate;
    @Mock
    private BrokerProducer brokerProducer;
    @Mock
    private IChatMapper chatMapper;

    private RoomSubscriptionRegistry registry;
    private ChatSocket chatSocket;

    @BeforeEach
    void setUp() {
        registry = new RoomSubscriptionRegistry(new InMemoryRoomPresenceRepo());
        chatSocket = new ChatSocket(chatService, messagingTemplate, brokerProducer, chatMapper, registry);
    }

    private static SimpMessageHeaderAccessor headers(String userId) {
        SimpMessageHeaderAccessor accessor = SimpMessageHeaderAccessor.create();
        accessor.setSessionId("session-" + userId);
        Map<String, Object> attributes = new HashMap<>();
        if (userId != null) {
            attributes.put("id", userId);
        }
        accessor.setSessionAttributes(attributes);
        return accessor;
    }

    @Test
    void sendMessageBroadcastsAndNotifiesAbsentReceiver() {
        when(chatService.sendMessage("a:b", request, "a")).thenReturn(event);
        when(chatMapper.toResponse(event)).thenReturn(response);

        assertThat(chatSocket.sendMessage("a:b", request, headers("a"))).isEqualTo(response);

        verify(messagingTemplate).convertAndSend("/topic/room/a:b", event);
        verify(brokerProducer).publishNotification(event);
    }

    @Test
    void sendMessageSkipsNotificationWhenReceiverInRoom() {
        registry.subscribe("s1", "sub-1", "a:b", "b");
        when(chatService.sendMessage("a:b", request, "a")).thenReturn(event);
        when(chatMapper.toResponse(event)).thenReturn(response);

        chatSocket.sendMessage("a:b", request, headers("a"));

        verify(messagingTemplate).convertAndSend("/topic/room/a:b", event);
        verify(brokerProducer, never()).publishNotification(event);
    }

    @Test
    void sendMessageRejectsUnauthenticatedSession() {
        assertThatThrownBy(() -> chatSocket.sendMessage("a:b", request, headers(null))).isInstanceOf(RuntimeException.class);
        verifyNoInteractions(chatService, messagingTemplate, brokerProducer);
    }

    @Test
    void enterRoomSubscribesMarksReadAndConfirms() {
        chatSocket.enterRoom("a:b", headers("b"));

        assertThat(registry.isUserSubscribedToRoom("a:b", "b")).isTrue();
        verify(chatService).markMessagesAsRead("a:b", "b");
        verify(messagingTemplate).convertAndSendToUser("b", "/queue/room-entered", "a:b");
    }

    @Test
    void leaveRoomUnsubscribesUser() {
        chatSocket.enterRoom("a:b", headers("b"));

        chatSocket.leaveRoom("a:b", headers("b"));

        assertThat(registry.isUserSubscribedToRoom("a:b", "b")).isFalse();
    }
}
