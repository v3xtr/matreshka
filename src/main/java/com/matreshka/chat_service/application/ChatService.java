package com.matreshka.chat_service.application;

import com.matreshka.chat_service.application.port.IChatService;
import com.matreshka.chat_service.delivery.broker.dto.NotificationEvent;
import com.matreshka.chat_service.delivery.http.dto.*;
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
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
@Slf4j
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

        String roomId = Stream.of(request.userA(), request.userB())
                .sorted()
                .collect(Collectors.joining(":"));

        return roomRepository.findById(roomId)
                .map(RoomDocument::getId)
                .orElseGet(() -> {
                    RoomDocument room = new RoomDocument();
                    room.setId(roomId);
                    room.setParticipants(List.of(request.userA(), request.userB()));
                    room.setProductId(UUID.fromString(request.productId()));
                    return roomRepository.save(room).getId();
                });
    }

    @Override
    public RoomResponseDTO getRoom(String roomId, String userId) {
        RoomDocument room = findRoom(roomId);
        requireParticipant(room, userId);
        return roomMapper.toResponse(room);
    }

    @Override
    public NotificationEvent sendMessage(String roomId, SendMessageRequestDTO messageDto, String senderId) {
        RoomDocument room = findRoom(normalizeRoomId(roomId));
        requireParticipant(room, senderId);

        MessageDocument message = chatMapper.toDocument(messageDto);
        message.setRoomId(roomId);
        message.setSenderId(senderId);
        message.setCreatedAt(LocalDateTime.now());
        messageRepository.save(message);

        String receiverId = receiverOf(room, senderId);

        return new NotificationEvent(
                message.getId(),
                senderId,
                receiverId,
                roomId,
                message.getMessage(),
                false,
                message.getCreatedAt()
        );
    }

    @Override
    public void setRead(String roomId, String messageId, String userId) {
        RoomDocument room = findRoom(roomId);
        requireParticipant(room, userId);

        MessageDocument message = messageRepository
                .findByIdAndRoomId(messageId, roomId)
                .orElseThrow(() -> new NotFoundException("Сообщение не найдено"));

        message.setIsRead(true);

        messageRepository.save(message);
    }

    private RoomDocument findRoom(String roomId) {
        return roomRepository.findById(roomId)
                .orElseThrow(() -> new NotFoundException("Комната не найдена"));
    }

    private void requireParticipant(RoomDocument room, String userId) {
        if (!room.getParticipants().contains(userId)) {
            throw new ForbiddenException("Вы не состоите в этой комнате");
        }
    }

    @Override
    public List<MessageResponseDTO> searchMessages(String roomId, String query, String userId) {
        requireParticipant(findRoom(normalizeRoomId(roomId)), userId);

        return messageRepository.findByRoomIdAndMessageContainingIgnoreCase(roomId, query)
                .stream()
                .map(chatMapper::toResponse)
                .toList();
    }

    @Override
    public String getReceiverId(String roomId, String senderId) {
        String normalizedRoomId = normalizeRoomId(roomId);
        log.info("Looking for room with id: '{}'", normalizedRoomId);
        return receiverOf(findRoom(normalizedRoomId), senderId);
    }

    private String receiverOf(RoomDocument room, String senderId) {
        return room.getParticipants().stream()
                .filter(id -> !id.equals(senderId))
                .findFirst()
                .orElseThrow(() -> new NotFoundException("Второй участник не найден"));
    }

    private String normalizeRoomId(String roomId) {
        String[] parts = roomId.split(":");

        if (parts.length != 2) {
            return roomId;
        }
        return Stream.of(parts)
                .sorted()
                .collect(Collectors.joining(":"));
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
        String normalizedRoomId = normalizeRoomId(roomId);
        requireParticipant(findRoom(normalizedRoomId), userId);

        List<MessageDocument> unreadMessages = messageRepository
                .findByRoomIdAndSenderIdNotAndIsReadFalse(normalizedRoomId, userId);

        unreadMessages.forEach(msg -> msg.setIsRead(true));

        messageRepository.saveAll(unreadMessages);
    }

    @Override
    public boolean isParticipant(String roomId, String userId) {
        return userId != null && roomRepository.findById(normalizeRoomId(roomId))
                .map(room -> room.getParticipants().contains(userId))
                .orElse(false);
    }
}
