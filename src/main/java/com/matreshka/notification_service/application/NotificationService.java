package com.matreshka.notification_service.application;

import com.matreshka.notification_service.application.port.INotificationService;
import com.matreshka.notification_service.application.port.IPushNotificationSender;
import com.matreshka.notification_service.delivery.http.dto.NotificationRequestDTO;
import com.matreshka.notification_service.delivery.http.dto.NotificationResponseDTO;
import com.matreshka.notification_service.internal.infrastructure.persistence.persistence.NotificationEntity;
import com.matreshka.notification_service.internal.infrastructure.persistence.persistence.PushTokenEntity;
import com.matreshka.notification_service.internal.models.AuthNotificationEvent;
import com.matreshka.notification_service.internal.models.ChatNotificationEvent;
import com.matreshka.notification_service.internal.mapper.NotificationMapper;
import com.matreshka.notification_service.internal.repo.INotificationRepo;
import com.matreshka.notification_service.internal.repo.IPushTokenRepo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationService implements INotificationService {

    private final INotificationRepo notificationRepo;
    private final IPushTokenRepo pushTokenRepo;
    private final NotificationMapper notificationMapper;
    private final IPushNotificationSender pushNotificationSender;

    @Override
    public List<NotificationResponseDTO> getNotifications(String userId) {
        return notificationRepo.findAllByUserId(userId)
                .stream()
                .map(notificationMapper::toResponse)
                .toList();
    }

    @Override
    public void sendPush(String fromUserId, String userId, String messageBody) {
        Optional<String> tokenOpt = pushTokenRepo.findByUserId(userId).map(PushTokenEntity::getToken);
        if (tokenOpt.isEmpty()) {
            log.info("No push token for userId {}, skipping send", userId);
            return;
        }
        String token = tokenOpt.get();

        Map<String, String> data = Map.of(
                "senderId", fromUserId,
                "type", "CHAT_MESSAGE"
        );

        pushNotificationSender.sendPush(
                token,
                "Новое сообщение от " + fromUserId,
                messageBody,
                data,
                () -> {
                    pushTokenRepo.deleteByUserId(userId);
                    log.info("Removed stale push token for userId {}", userId);
                }
        );
    }

    @Override
    @Transactional
    public void saveToken(String userId, NotificationRequestDTO notificationRequestDTO){
        PushTokenEntity entity = pushTokenRepo.findByUserId(userId)
                .orElseGet(() -> PushTokenEntity.builder().userId(userId).build());
        entity.setToken(notificationRequestDTO.token());
        pushTokenRepo.save(entity);
        log.info("Saved push token of user {}", userId);
    }

    @Override
    @Transactional
    public void saveNotification(ChatNotificationEvent event) {
        NotificationEntity entity = notificationMapper.toEntity(event);
        notificationRepo.save(entity);
        log.info("Stored chat notification {} for user {}", event.id(), event.receiverId());
    }

    @Override
    @Transactional
    public void saveNotification(AuthNotificationEvent event){
        NotificationEntity entity = notificationMapper.toEntity(event);
        notificationRepo.save(entity);
        log.info("Stored notification {} for user {}", event.id(), event.receiverId());
    }
}
