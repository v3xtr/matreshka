package com.matreshka.chat_service.internal.infrastructure.mapper;

import com.matreshka.chat_service.delivery.broker.dto.NotificationEvent;
import com.matreshka.chat_service.delivery.http.dto.MessageResponseDTO;
import com.matreshka.chat_service.delivery.http.dto.RoomResponseDTO;
import com.matreshka.chat_service.delivery.http.dto.SendMessageRequestDTO;
import com.matreshka.chat_service.internal.infrastructure.persistence.MessageDocument;
import com.matreshka.chat_service.internal.infrastructure.persistence.RoomDocument;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class MapperTest {

    private final IRoomMapper roomMapper = new IRoomMapperImpl();
    private final IChatMapper chatMapper = new IChatMapperImpl();

    @Test
    void roomMapsParticipantsAndProductId() {
        UUID productId = UUID.randomUUID();
        RoomDocument room = new RoomDocument();
        room.setParticipants(List.of("a", "b"));
        room.setProductId(productId);

        assertThat(roomMapper.toResponse(room)).isEqualTo(new RoomResponseDTO("a", "b", productId.toString()));
    }

    @Test
    void roomWithoutParticipantsOrProductMapsToNulls() {
        assertThat(roomMapper.toResponse(new RoomDocument())).isEqualTo(new RoomResponseDTO(null, null, null));
    }

    @Test
    void sendRequestMapsToUnreadDocument() {
        MessageDocument document = chatMapper.toDocument(new SendMessageRequestDTO("a", "hi"));

        assertThat(document.getMessage()).isEqualTo("hi");
        assertThat(document.getIsRead()).isFalse();
        assertThat(document.getId()).isNull();
    }

    @Test
    void notificationMapsToMessageResponse() {
        LocalDateTime createdAt = LocalDateTime.now();

        assertThat(chatMapper.toResponse(new NotificationEvent("m1", "a", "b", "a:b", "hi", true, createdAt)))
                .isEqualTo(new MessageResponseDTO("m1", "a", "a:b", "hi", true, createdAt));
    }
}
