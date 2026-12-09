package com.matreshka.chat_service.delivery.socket;

import com.matreshka.chat_service.application.port.IChatService;
import com.matreshka.chat_service.delivery.broker.BrokerProducer;
import com.matreshka.chat_service.delivery.broker.dto.NotificationEvent;
import com.matreshka.chat_service.delivery.http.dto.ErrorResponse;
import com.matreshka.chat_service.delivery.http.dto.MessageResponseDTO;
import com.matreshka.chat_service.delivery.http.dto.SendMessageRequestDTO;
import com.matreshka.chat_service.internal.domain.RoomIds;
import com.matreshka.chat_service.internal.components.RoomSubscriptionRegistry;
import com.matreshka.chat_service.internal.exceptions.ForbiddenException;
import com.matreshka.chat_service.internal.exceptions.NotFoundException;
import com.matreshka.chat_service.internal.infrastructure.mapper.IChatMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.stereotype.Controller;

import java.util.Objects;

@RequiredArgsConstructor
@Controller
@Slf4j
public class ChatSocket {

    private final IChatService chatService;
    private final SimpMessagingTemplate messagingTemplate;
    private final BrokerProducer brokerProducer;
    private final IChatMapper chatMapper;
    private final RoomSubscriptionRegistry subscriptionRegistry;

    @MessageMapping("/chat.sendMessage/{roomId}")
    public MessageResponseDTO sendMessage(@DestinationVariable String roomId,
                                          SendMessageRequestDTO message,
                                          SimpMessageHeaderAccessor headerAccessor) {

        String senderId = extractUserId(headerAccessor);

        NotificationEvent event = chatService.sendMessage(roomId, message, senderId);

        MessageResponseDTO messageResponse = chatMapper.toResponse(event);

        messagingTemplate.convertAndSend(RoomIds.topic(event.roomId()), event);

        boolean receiverInRoom = subscriptionRegistry.isUserSubscribedToRoom(event.roomId(), event.receiverId());
        log.info("receiverId={}, roomId={}, receiverInRoom={}", event.receiverId(), event.roomId(), receiverInRoom);

        if (!receiverInRoom) {
            brokerProducer.publishNotification(event);
        }

        return messageResponse;
    }

    @MessageMapping("/chat.enterRoom/{roomId}")
    public void enterRoom(@DestinationVariable String roomId, SimpMessageHeaderAccessor headerAccessor) {
        String userId = extractUserId(headerAccessor);
        String canonicalRoomId = RoomIds.canonical(roomId);

        chatService.markMessagesAsRead(canonicalRoomId, userId);
        subscriptionRegistry.subscribe(userId + ":" + canonicalRoomId, canonicalRoomId, userId);
        messagingTemplate.convertAndSendToUser(userId, "/queue/room-entered", canonicalRoomId);
    }

    @MessageMapping("/chat.leaveRoom/{roomId}")
    public void leaveRoom(@DestinationVariable String roomId, SimpMessageHeaderAccessor headerAccessor) {
        String userId = extractUserId(headerAccessor);

        subscriptionRegistry.unsubscribeBySession(userId + ":" + RoomIds.canonical(roomId));
    }

    @MessageExceptionHandler({NotFoundException.class, ForbiddenException.class})
    @SendToUser(destinations = "/queue/errors", broadcast = false)
    public ErrorResponse handleRejected(RuntimeException e) {
        log.warn("STOMP message rejected: {}", e.getMessage());
        return new ErrorResponse(e.getMessage());
    }

    @MessageExceptionHandler
    @SendToUser(destinations = "/queue/errors", broadcast = false)
    public ErrorResponse handleException(Exception e) {
        log.error("Internal server error while handling STOMP message", e);
        return new ErrorResponse("Внутренняя ошибка сервера");
    }

    private String extractUserId(SimpMessageHeaderAccessor headerAccessor) {
        String userId = (String) Objects.requireNonNull(headerAccessor.getSessionAttributes()).get("id");

        if (userId == null) {
            throw new RuntimeException("Unauthorized WebSocket connection");
        }

        return userId;
    }
}