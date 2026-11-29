package com.matreshka.notification_service.internal.mapper;

import com.matreshka.notification_service.delivery.http.dto.NotificationResponseDTO;
import com.matreshka.notification_service.internal.models.AuthNotificationEvent;
import com.matreshka.notification_service.internal.models.ChatNotificationEvent;
import com.matreshka.notification_service.internal.infrastructure.persistence.persistence.NotificationEntity;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface NotificationMapper {

    @Mapping(target = "title", expression = "java(\"Новое сообщение от \" + notificationEvent.senderId())")
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "isRead", ignore = true)
    @Mapping(target = "body", source = "message")
    @Mapping(target = "userId", source = "receiverId")
    @Mapping(target = "fromUserId", source = "senderId")
    NotificationEntity toEntity(ChatNotificationEvent notificationEvent);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "title", constant = AuthNotificationEvent.SYSTEM_TITLE)
    @Mapping(target = "isRead", ignore = true)
    @Mapping(target = "body", source = "message")
    @Mapping(target = "userId", source = "receiverId")
    @Mapping(target = "fromUserId", source = "senderId", defaultValue = AuthNotificationEvent.SYSTEM_SENDER_ID)
    NotificationEntity toEntity(AuthNotificationEvent notificationEvent);

    @Mapping(target = "message", source = "body")
    @Mapping(target = "createdAt", expression = "java(entity.getCreatedAt() != null ? entity.getCreatedAt().toString() : null)")
    NotificationResponseDTO toResponse(NotificationEntity entity);
}