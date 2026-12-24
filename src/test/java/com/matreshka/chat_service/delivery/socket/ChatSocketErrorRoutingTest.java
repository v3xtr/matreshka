package com.matreshka.chat_service.delivery.socket;

import com.matreshka.chat_service.internal.repo.InMemoryRoomPresenceRepo;
import com.matreshka.chat_service.application.port.IChatService;
import com.matreshka.chat_service.delivery.broker.BrokerProducer;
import com.matreshka.chat_service.delivery.http.dto.ErrorResponse;
import com.matreshka.chat_service.delivery.http.dto.SendMessageRequestDTO;
import com.matreshka.chat_service.internal.components.RoomSubscriptionRegistry;
import com.matreshka.chat_service.internal.exceptions.ForbiddenException;
import com.matreshka.chat_service.internal.exceptions.NotFoundException;
import com.matreshka.chat_service.internal.infrastructure.mapper.IChatMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticApplicationContext;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.SubscribableChannel;
import org.springframework.messaging.converter.JacksonJsonMessageConverter;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.util.MimeTypeUtils;
import org.springframework.web.socket.messaging.WebSocketAnnotationMethodMessageHandler;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ChatSocketErrorRoutingTest {

    private final IChatService chatService = mock(IChatService.class);
    private final SimpMessagingTemplate messagingTemplate = mock(SimpMessagingTemplate.class);
    private final BrokerProducer brokerProducer = mock(BrokerProducer.class);
    private final List<Message<?>> brokerMessages = new ArrayList<>();

    private WebSocketAnnotationMethodMessageHandler handler;

    @BeforeEach
    void setUp() {
        StaticApplicationContext context = new StaticApplicationContext();
        context.registerBean(ChatSocket.class, () -> new ChatSocket(chatService, messagingTemplate, brokerProducer,
                mock(IChatMapper.class), new RoomSubscriptionRegistry(new InMemoryRoomPresenceRepo())));
        context.registerBean(ChatSocketExceptionHandler.class);
        context.refresh();

        MessageChannel brokerChannel = (message, timeout) -> brokerMessages.add(message);
        handler = new WebSocketAnnotationMethodMessageHandler(mock(SubscribableChannel.class), mock(MessageChannel.class),
                new SimpMessagingTemplate(brokerChannel));
        handler.setDestinationPrefixes(List.of("/app"));
        handler.setMessageConverter(new JacksonJsonMessageConverter());
        handler.setApplicationContext(context);
        handler.afterPropertiesSet();
    }

    private static Message<byte[]> send(String roomId, String userId) {
        SimpMessageHeaderAccessor accessor = SimpMessageHeaderAccessor.create(SimpMessageType.MESSAGE);
        accessor.setDestination("/app/chat.sendMessage/" + roomId);
        accessor.setSessionId("s1");
        Map<String, Object> attributes = new HashMap<>();
        attributes.put("id", userId);
        accessor.setSessionAttributes(attributes);
        accessor.setUser(new UsernamePasswordAuthenticationToken(userId, null, Collections.emptyList()));
        accessor.setContentType(MimeTypeUtils.APPLICATION_JSON);
        byte[] payload = "{\"message\":\"hi\"}".getBytes(StandardCharsets.UTF_8);
        return MessageBuilder.createMessage(payload, accessor.getMessageHeaders());
    }

    private Message<?> singleBrokerMessage() {
        assertThat(brokerMessages).hasSize(1);
        return brokerMessages.getFirst();
    }

    private static Object payload(Message<?> message) {
        return message.getPayload();
    }

    @Test
    void missingRoomIsReportedToSendingSessionOnly() {
        when(chatService.sendMessage(eq("x:y"), any(SendMessageRequestDTO.class), eq("a")))
                .thenThrow(new NotFoundException("Комната не найдена"));

        handler.handleMessage(send("x:y", "a"));

        Message<?> error = singleBrokerMessage();
        SimpMessageHeaderAccessor headers = SimpMessageHeaderAccessor.wrap(error);
        assertThat(headers.getDestination()).isEqualTo("/user/a/queue/errors");
        assertThat(headers.getSessionId()).isEqualTo("s1");
        assertThat(payload(error)).isEqualTo(new ErrorResponse("Комната не найдена"));
        verifyNoInteractions(messagingTemplate, brokerProducer);
    }

    @Test
    void nonParticipantIsReportedToSender() {
        when(chatService.sendMessage(eq("b:c"), any(SendMessageRequestDTO.class), eq("a")))
                .thenThrow(new ForbiddenException("Вы не состоите в этой комнате"));

        handler.handleMessage(send("b:c", "a"));

        Message<?> error = singleBrokerMessage();
        assertThat(SimpMessageHeaderAccessor.wrap(error).getDestination()).isEqualTo("/user/a/queue/errors");
        assertThat(payload(error)).isEqualTo(new ErrorResponse("Вы не состоите в этой комнате"));
        verifyNoInteractions(messagingTemplate, brokerProducer);
    }

    @Test
    void unexpectedFailureHidesDetails() {
        when(chatService.sendMessage(eq("a:b"), any(SendMessageRequestDTO.class), eq("a")))
                .thenThrow(new IllegalStateException("db down"));

        handler.handleMessage(send("a:b", "a"));

        assertThat(payload(singleBrokerMessage())).isEqualTo(new ErrorResponse("Внутренняя ошибка сервера"));
    }
}
