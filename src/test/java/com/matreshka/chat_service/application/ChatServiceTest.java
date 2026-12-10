package com.matreshka.chat_service.application;

import com.matreshka.chat_service.delivery.broker.dto.NotificationEvent;
import com.matreshka.chat_service.delivery.http.dto.CreateRoomRequestDTO;
import com.matreshka.chat_service.delivery.http.dto.MessageResponseDTO;
import com.matreshka.chat_service.delivery.http.dto.RoomResponseDTO;
import com.matreshka.chat_service.delivery.http.dto.SendMessageRequestDTO;
import com.matreshka.chat_service.internal.exceptions.ConflictException;
import com.matreshka.chat_service.internal.exceptions.ForbiddenException;
import com.matreshka.chat_service.internal.exceptions.NotFoundException;
import com.matreshka.chat_service.internal.infrastructure.mapper.IChatMapper;
import com.matreshka.chat_service.internal.infrastructure.mapper.IRoomMapper;
import com.matreshka.chat_service.internal.infrastructure.persistence.MessageDocument;
import com.matreshka.chat_service.internal.infrastructure.persistence.RoomDocument;
import com.matreshka.chat_service.internal.repo.IMessageRepo;
import com.matreshka.chat_service.internal.repo.IRoomRepo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatServiceTest {

    @Mock
    private IMessageRepo messageRepository;
    @Mock
    private IRoomRepo roomRepository;
    @Mock
    private IChatMapper chatMapper;
    @Mock
    private IRoomMapper roomMapper;
    @InjectMocks
    private ChatService chatService;

    private static RoomDocument room(String id, String... participants) {
        RoomDocument room = new RoomDocument();
        room.setId(id);
        room.setParticipants(List.of(participants));
        return room;
    }

    @Test
    void getOrCreateRoomRejectsRoomWithSelf() {
        assertThatThrownBy(() -> chatService.getOrCreateRoom(new CreateRoomRequestDTO("a", "a", UUID.randomUUID()), "a"))
                .isInstanceOf(ConflictException.class);
        verifyNoInteractions(roomRepository);
    }

    @Test
    void getOrCreateRoomReturnsExistingRoomWithSortedId() {
        when(roomRepository.findById("a:b")).thenReturn(Optional.of(room("a:b", "a", "b")));

        assertThat(chatService.getOrCreateRoom(new CreateRoomRequestDTO("b", "a", UUID.randomUUID()), "a")).isEqualTo("a:b");
        verify(roomRepository, never()).save(any());
    }

    @Test
    void getOrCreateRoomCreatesNewRoom() {
        UUID productId = UUID.randomUUID();
        when(roomRepository.findById("a:b")).thenReturn(Optional.empty());
        when(roomRepository.save(any(RoomDocument.class))).thenAnswer(inv -> inv.getArgument(0));

        assertThat(chatService.getOrCreateRoom(new CreateRoomRequestDTO("b", "a", productId), "b")).isEqualTo("a:b");

        ArgumentCaptor<RoomDocument> captor = ArgumentCaptor.forClass(RoomDocument.class);
        verify(roomRepository).save(captor.capture());
        assertThat(captor.getValue().getParticipants()).containsExactly("b", "a");
        assertThat(captor.getValue().getProductId()).isEqualTo(productId);
    }

    @Test
    void getRoomThrowsNotFoundWhenMissing() {
        when(roomRepository.findById("x")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> chatService.getRoom("x", "a")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void getRoomForbidsNonParticipant() {
        when(roomRepository.findById("a:b")).thenReturn(Optional.of(room("a:b", "a", "b")));

        assertThatThrownBy(() -> chatService.getRoom("a:b", "c")).isInstanceOf(ForbiddenException.class);
    }

    @Test
    void getRoomMapsRoomForParticipant() {
        RoomDocument room = room("a:b", "a", "b");
        RoomResponseDTO response = new RoomResponseDTO("a", "b", null);
        when(roomRepository.findById("a:b")).thenReturn(Optional.of(room));
        when(roomMapper.toResponse(room)).thenReturn(response);

        assertThat(chatService.getRoom("a:b", "a")).isEqualTo(response);
    }

    @Test
    void sendMessageSavesMessageAndBuildsNotificationForReceiver() {
        SendMessageRequestDTO dto = new SendMessageRequestDTO("a", "hi");
        MessageDocument document = new MessageDocument();
        document.setMessage("hi");
        when(chatMapper.toDocument(dto)).thenReturn(document);
        when(messageRepository.save(document)).thenAnswer(inv -> {
            document.setId("m1");
            return document;
        });
        when(roomRepository.findById("a:b")).thenReturn(Optional.of(room("a:b", "a", "b")));

        NotificationEvent event = chatService.sendMessage("b:a", dto, "a");

        assertThat(event.id()).isEqualTo("m1");
        assertThat(event.senderId()).isEqualTo("a");
        assertThat(event.receiverId()).isEqualTo("b");
        assertThat(event.roomId()).isEqualTo("a:b");
        assertThat(event.message()).isEqualTo("hi");
        assertThat(event.isRead()).isFalse();
        assertThat(event.createdAt()).isNotNull();
        assertThat(document.getRoomId()).isEqualTo("a:b");
        assertThat(document.getSenderId()).isEqualTo("a");
    }

    @Test
    void sendMessageForbidsNonParticipant() {
        when(roomRepository.findById("a:b")).thenReturn(Optional.of(room("a:b", "a", "b")));

        assertThatThrownBy(() -> chatService.sendMessage("a:b", new SendMessageRequestDTO("c", "hi"), "c"))
                .isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(messageRepository, chatMapper);
    }

    @Test
    void sendMessageThrowsNotFoundWhenRoomMissing() {
        when(roomRepository.findById("a:b")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> chatService.sendMessage("a:b", new SendMessageRequestDTO("a", "hi"), "a"))
                .isInstanceOf(NotFoundException.class);
        verifyNoInteractions(messageRepository);
    }

    @Test
    void sendMessageFailsWhenRoomHasNoOtherParticipant() {
        when(roomRepository.findById("a:b")).thenReturn(Optional.of(room("a:b", "a")));
        when(chatMapper.toDocument(any())).thenReturn(new MessageDocument());

        assertThatThrownBy(() -> chatService.sendMessage("a:b", new SendMessageRequestDTO("a", "hi"), "a"))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void setReadMarksMessageAsRead() {
        MessageDocument message = new MessageDocument();
        when(roomRepository.findById("a:b")).thenReturn(Optional.of(room("a:b", "a", "b")));
        when(messageRepository.findByIdAndRoomId("m1", "a:b")).thenReturn(Optional.of(message));

        chatService.setRead("a:b", "m1", "b");

        assertThat(message.getIsRead()).isTrue();
        verify(messageRepository).save(message);
    }

    @Test
    void setReadIgnoresOwnMessage() {
        MessageDocument message = new MessageDocument();
        message.setSenderId("b");
        when(roomRepository.findById("a:b")).thenReturn(Optional.of(room("a:b", "a", "b")));
        when(messageRepository.findByIdAndRoomId("m1", "a:b")).thenReturn(Optional.of(message));

        chatService.setRead("a:b", "m1", "b");

        assertThat(message.getIsRead()).isNotEqualTo(Boolean.TRUE);
        verify(messageRepository, never()).save(any());
    }

    @Test
    void setReadForbidsNonParticipant() {
        when(roomRepository.findById("a:b")).thenReturn(Optional.of(room("a:b", "a", "b")));

        assertThatThrownBy(() -> chatService.setRead("a:b", "m1", "c")).isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(messageRepository);
    }

    @Test
    void setReadFailsWhenMessageMissing() {
        when(roomRepository.findById("a:b")).thenReturn(Optional.of(room("a:b", "a", "b")));
        when(messageRepository.findByIdAndRoomId("m1", "a:b")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> chatService.setRead("a:b", "m1", "a")).isInstanceOf(NotFoundException.class);
        verify(messageRepository, never()).save(any());
    }

    @Test
    void searchMessagesMapsResults() {
        when(roomRepository.findById("a:b")).thenReturn(Optional.of(room("a:b", "a", "b")));
        MessageDocument document = new MessageDocument();
        MessageResponseDTO dto = new MessageResponseDTO("m1", "a", "a:b", "hi", false, LocalDateTime.now());
        when(messageRepository.findByRoomIdAndMessageContainingIgnoreCase("a:b", "h")).thenReturn(List.of(document));
        when(chatMapper.toResponse(document)).thenReturn(dto);

        assertThat(chatService.searchMessages("a:b", "h", "a")).containsExactly(dto);
    }

    @Test
    void markMessagesAsReadUpdatesUnreadMessagesInNormalizedRoom() {
        when(roomRepository.findById("a:b")).thenReturn(Optional.of(room("a:b", "a", "b")));
        MessageDocument first = new MessageDocument();
        MessageDocument second = new MessageDocument();
        List<MessageDocument> unread = List.of(first, second);
        when(messageRepository.findByRoomIdAndSenderIdNotAndIsReadFalse("a:b", "b")).thenReturn(unread);

        chatService.markMessagesAsRead("b:a", "b");

        assertThat(unread).allMatch(MessageDocument::getIsRead);
        verify(messageRepository).saveAll(unread);
    }

    @Test
    void getOrCreateRoomForbidsCreatingRoomForOtherUsers() {
        assertThatThrownBy(() -> chatService.getOrCreateRoom(new CreateRoomRequestDTO("a", "b", UUID.randomUUID()), "c"))
                .isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(roomRepository);
    }

    @Test
    void searchMessagesForbidsNonParticipant() {
        when(roomRepository.findById("a:b")).thenReturn(Optional.of(room("a:b", "a", "b")));

        assertThatThrownBy(() -> chatService.searchMessages("a:b", "h", "c")).isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(messageRepository);
    }

    @Test
    void markMessagesAsReadForbidsNonParticipant() {
        when(roomRepository.findById("a:b")).thenReturn(Optional.of(room("a:b", "a", "b")));

        assertThatThrownBy(() -> chatService.markMessagesAsRead("b:a", "c")).isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(messageRepository);
    }

    @Test
    void isParticipantChecksNormalizedRoom() {
        when(roomRepository.findById("a:b")).thenReturn(Optional.of(room("a:b", "a", "b")));

        assertThat(chatService.isParticipant("b:a", "a")).isTrue();
        assertThat(chatService.isParticipant("b:a", "c")).isFalse();
        assertThat(chatService.isParticipant("b:a", null)).isFalse();
    }
}
