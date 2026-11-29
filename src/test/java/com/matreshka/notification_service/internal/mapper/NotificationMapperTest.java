package com.matreshka.notification_service.internal.mapper;

import com.matreshka.notification_service.delivery.http.dto.NotificationResponseDTO;
import com.matreshka.notification_service.internal.infrastructure.persistence.persistence.NotificationEntity;
import com.matreshka.notification_service.internal.models.AuthNotificationEvent;
import com.matreshka.notification_service.internal.models.ChatNotificationEvent;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class NotificationMapperTest {

    private final NotificationMapper mapper = Mappers.getMapper(NotificationMapper.class);

    @Test
    void chatEventMapsToUnreadEntity() {
        ChatNotificationEvent event = new ChatNotificationEvent("1", "u2", "u1", "r", "hi", true, LocalDateTime.now());

        NotificationEntity entity = mapper.toEntity(event);

        assertThat(entity.getId()).isNull();
        assertThat(entity.getBody()).isEqualTo("hi");
        assertThat(entity.getUserId()).isEqualTo("u1");
        assertThat(entity.getFromUserId()).isEqualTo("u2");
        assertThat(entity.getTitle()).isEqualTo("Новое сообщение от u2");
        assertThat(entity.isRead()).isFalse();
    }

    @Test
    void authEventMapsReceiverAndMessage() {
        AuthNotificationEvent event = new AuthNotificationEvent("1", "u1", "welcome", LocalDateTime.now(), null);

        NotificationEntity entity = mapper.toEntity(event);

        assertThat(entity.getId()).isNull();
        assertThat(entity.getBody()).isEqualTo("welcome");
        assertThat(entity.getUserId()).isEqualTo("u1");
        assertThat(entity.getTitle()).isEqualTo(AuthNotificationEvent.SYSTEM_TITLE);
        assertThat(entity.isRead()).isFalse();
    }

    @Test
    void authEventWithoutSenderMapsToSystemSender() {
        AuthNotificationEvent event = new AuthNotificationEvent("1", "u1", "welcome", LocalDateTime.now(), null);

        assertThat(mapper.toEntity(event).getFromUserId()).isEqualTo(AuthNotificationEvent.SYSTEM_SENDER_ID);
    }

    @Test
    void authEventWithSenderKeepsSender() {
        AuthNotificationEvent event = new AuthNotificationEvent("1", "u1", "welcome", LocalDateTime.now(), "u2");

        assertThat(mapper.toEntity(event).getFromUserId()).isEqualTo("u2");
    }

    @Test
    void entityMapsToResponseWithStringTimestamp() {
        UUID id = UUID.randomUUID();
        LocalDateTime createdAt = LocalDateTime.of(2026, 1, 2, 3, 4, 5);
        NotificationEntity entity = NotificationEntity.builder().id(id).body("hi").fromUserId("u2").createdAt(createdAt).build();

        assertThat(mapper.toResponse(entity)).isEqualTo(new NotificationResponseDTO(id, "hi", "u2", createdAt.toString()));
    }

    @Test
    void missingTimestampMapsToNull() {
        assertThat(mapper.toResponse(NotificationEntity.builder().body("hi").build()).createdAt()).isNull();
    }
}
