package com.matreshka.chat_service.application;

import com.matreshka.chat_service.application.port.IChatService;
import com.matreshka.chat_service.delivery.broker.dto.NotificationEvent;
import com.matreshka.chat_service.delivery.http.dto.*;
import com.matreshka.chat_service.internal.domain.RoomIds;
import com.matreshka.chat_service.internal.exceptions.ConflictException;
import com.matreshka.chat_service.internal.exceptions.ForbiddenException;
import com.matreshka.chat_service.internal.exceptions.NotFoundException;
import com.matreshka.chat_service.internal.infrastructure.mapper.IChatMapper;
import com.matreshka.chat_service.internal.infrastructure.mapper.IRoomMapper;
import com.matreshka.chat_service.internal.infrastructure.persistence.*;
import com.matreshka.chat_service.internal.repo.IMessageRepo;
import com.matreshka.chat_service.internal.repo.IRoomRepo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChatService implements IChatService {

    private final IMessageRepo messageRepository;
    private final IRoomRepo roomRepository;
    private final IChatMapper chatMapper;
    private final IRoomMapper roomMapper;

    @Override
    public String getOrCreateRoom(CreateRoomRequestDTO request, String userId) {
        if (request.userA().equals(request.userB())) {
            throw new ConflictException("Нельзя создать комнату с самим собой");
        }

        if (!request.userA().equals(userId) && !request.userB().equals(userId)) {
            throw new ForbiddenException("Нельзя создать комнату для других пользователей");
        }

        String roomId = RoomIds.of(request.userA(), request.userB());

        return roomRepository.findById(roomId)
                .map(RoomDocument::getId)
                .orElseGet(() -> {
                    RoomDocument room = new RoomDocument();
                    room.setId(roomId);
                    room.setParticipants(List.of(request.userA(), request.userB()));
                    room.setProductId(request.productId());
                    String createdId = roomRepository.save(room).getId();
                    log.info("User {} created room {} for advert {}", userId, createdId, request.productId());
                    return createdId;
                });
    }

    @Override
    public RoomResponseDTO getRoom(String roomId, String userId) {
        return roomMapper.toResponse(findRoomOf(roomId, userId));
    }

    @Override
    public NotificationEvent sendMessage(String roomId, SendMessageRequestDTO messageDto, String senderId) {
        RoomDocument room = findRoomOf(roomId, senderId);

        MessageDocument message = chatMapper.toDocument(messageDto);
        message.setRoomId(room.getId());
        message.setSenderId(senderId);
        message.setCreatedAt(LocalDateTime.now());
        messageRepository.save(message);
        log.info("User {} sent message {} to room {}", senderId, message.getId(), room.getId());

        return new NotificationEvent(
                message.getId(),
                senderId,
                receiverOf(room, senderId),
                room.getId(),
                message.getMessage(),
                false,
                message.getCreatedAt()
        );
    }

    @Override
    public void setRead(String roomId, String messageId, String userId) {
        RoomDocument room = findRoomOf(roomId, userId);

        MessageDocument message = messageRepository
                .findByIdAndRoomId(messageId, room.getId())
                .orElseThrow(() -> new NotFoundException("Сообщение не найдено"));

        if (userId.equals(message.getSenderId())) {
            return;
        }

        message.setIsRead(true);
        messageRepository.save(message);
        log.info("User {} read message {} in room {}", userId, messageId, room.getId());
    }

    @Override
    public List<MessageResponseDTO> searchMessages(String roomId, String query, String userId) {
        RoomDocument room = findRoomOf(roomId, userId);

        return messageRepository.findByRoomIdAndMessageContainingIgnoreCase(room.getId(), query)
                .stream()
                .map(chatMapper::toResponse)
                .toList();
    }

    @Override
    public List<RoomResponseDTO> getUserRooms(String userId) {
        return roomRepository.findByParticipantsContains(userId)
                .stream()
                .map(roomMapper::toResponse)
                .toList();
    }

    @Override
    public void markMessagesAsRead(String roomId, String userId) {
        RoomDocument room = findRoomOf(roomId, userId);

        List<MessageDocument> unreadMessages = messageRepository
                .findByRoomIdAndSenderIdNotAndIsReadFalse(room.getId(), userId);

        unreadMessages.forEach(msg -> msg.setIsRead(true));

        messageRepository.saveAll(unreadMessages);
        log.info("User {} read {} message(s) in room {}", userId, unreadMessages.size(), room.getId());
    }

    @Override
    public boolean isParticipant(String roomId, String userId) {
        return userId != null && roomRepository.findById(RoomIds.canonical(roomId))
                .map(room -> room.getParticipants().contains(userId))
                .orElse(false);
    }

    private RoomDocument findRoomOf(String roomId, String userId) {
        RoomDocument room = roomRepository.findById(RoomIds.canonical(roomId))
                .orElseThrow(() -> new NotFoundException("Комната не найдена"));

        if (!room.getParticipants().contains(userId)) {
            throw new ForbiddenException("Вы не состоите в этой комнате");
        }
        return room;
    }

    private static String receiverOf(RoomDocument room, String senderId) {
        return room.getParticipants().stream()
                .filter(id -> !id.equals(senderId))
                .findFirst()
                .orElseThrow(() -> new NotFoundException("Второй участник не найден"));
    }
}
