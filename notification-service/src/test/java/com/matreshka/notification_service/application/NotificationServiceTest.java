package com.matreshka.notification_service.application;

import com.matreshka.notification_service.application.port.IPushNotificationSender;
import com.matreshka.notification_service.delivery.http.dto.NotificationRequestDTO;
import com.matreshka.notification_service.delivery.http.dto.NotificationResponseDTO;
import com.matreshka.notification_service.internal.infrastructure.persistence.persistence.NotificationEntity;
import com.matreshka.notification_service.internal.infrastructure.persistence.persistence.PushTokenEntity;
import com.matreshka.notification_service.internal.mapper.NotificationMapper;
import com.matreshka.notification_service.internal.models.AuthNotificationEvent;
import com.matreshka.notification_service.internal.models.ChatNotificationEvent;
import com.matreshka.notification_service.internal.repo.INotificationRepo;
import com.matreshka.notification_service.internal.repo.IPushTokenRepo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock
    private INotificationRepo notificationRepo;
    @Mock
    private IPushTokenRepo pushTokenRepo;
    @Mock
    private NotificationMapper notificationMapper;
    @Mock
    private IPushNotificationSender pushNotificationSender;
    @InjectMocks
    private NotificationService notificationService;

    @Test
    void getNotificationsMapsEveryEntity() {
        NotificationEntity entity = NotificationEntity.builder().body("hi").build();
        NotificationResponseDTO dto = new NotificationResponseDTO(UUID.randomUUID(), "hi", "u2", null);
        when(notificationRepo.findAllByUserId("u1")).thenReturn(List.of(entity));
        when(notificationMapper.toResponse(entity)).thenReturn(dto);

        assertThat(notificationService.getNotifications("u1")).containsExactly(dto);
    }

    @Test
    void sendPushSkipsWhenUserHasNoToken() {
        when(pushTokenRepo.findByUserId("u1")).thenReturn(Optional.empty());

        notificationService.sendPush("u2", "u1", "hello");

        verifyNoInteractions(pushNotificationSender);
    }

    @Test
    void sendPushDelegatesToSenderWithChatPayload() {
        when(pushTokenRepo.findByUserId("u1")).thenReturn(Optional.of(PushTokenEntity.builder().userId("u1").token("tok").build()));

        notificationService.sendPush("u2", "u1", "hello");

        verify(pushNotificationSender).sendPush(eq("tok"), eq("Новое сообщение от u2"), eq("hello"),
                eq(Map.of("senderId", "u2", "type", "CHAT_MESSAGE")), any(Runnable.class));
        verify(pushTokenRepo, never()).deleteByUserId(anyString());
    }

    @Test
    void unregisteredTokenCallbackDeletesUserToken() {
        when(pushTokenRepo.findByUserId("u1")).thenReturn(Optional.of(PushTokenEntity.builder().userId("u1").token("tok").build()));
        ArgumentCaptor<Runnable> callback = ArgumentCaptor.forClass(Runnable.class);

        notificationService.sendPush("u2", "u1", "hello");
        verify(pushNotificationSender).sendPush(anyString(), anyString(), anyString(), anyMap(), callback.capture());
        callback.getValue().run();

        verify(pushTokenRepo).deleteByUserId("u1");
    }

    @Test
    void saveTokenUpdatesExistingEntity() {
        PushTokenEntity existing = PushTokenEntity.builder().id(UUID.randomUUID()).userId("u1").token("old").build();
        when(pushTokenRepo.findByUserId("u1")).thenReturn(Optional.of(existing));

        notificationService.saveToken("u1", new NotificationRequestDTO("new"));

        verify(pushTokenRepo).save(existing);
        assertThat(existing.getToken()).isEqualTo("new");
    }

    @Test
    void saveTokenCreatesEntityForNewUser() {
        when(pushTokenRepo.findByUserId("u1")).thenReturn(Optional.empty());
        ArgumentCaptor<PushTokenEntity> saved = ArgumentCaptor.forClass(PushTokenEntity.class);

        notificationService.saveToken("u1", new NotificationRequestDTO("tok"));

        verify(pushTokenRepo).save(saved.capture());
        assertThat(saved.getValue().getUserId()).isEqualTo("u1");
        assertThat(saved.getValue().getToken()).isEqualTo("tok");
        assertThat(saved.getValue().getId()).isNull();
    }

    @Test
    void saveChatNotificationPersistsMappedEntity() {
        ChatNotificationEvent event = new ChatNotificationEvent("1", "u2", "u1", "r", "hi", false, LocalDateTime.now());
        NotificationEntity entity = new NotificationEntity();
        when(notificationMapper.toEntity(event)).thenReturn(entity);

        notificationService.saveNotification(event);

        verify(notificationRepo).save(entity);
    }

    @Test
    void saveAuthNotificationKeepsMappedSender() {
        AuthNotificationEvent event = new AuthNotificationEvent("1", "u1", "welcome", LocalDateTime.now(), "u2");
        NotificationEntity entity = NotificationEntity.builder().fromUserId("u2").build();
        when(notificationMapper.toEntity(event)).thenReturn(entity);

        notificationService.saveNotification(event);

        verify(notificationRepo).save(entity);
        assertThat(entity.getFromUserId()).isEqualTo("u2");
    }
}
