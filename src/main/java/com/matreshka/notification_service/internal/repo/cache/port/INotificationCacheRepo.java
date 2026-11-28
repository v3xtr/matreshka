package com.matreshka.notification_service.internal.repo.cache.port;

import com.matreshka.notification_service.internal.models.ChatNotificationEvent;

import java.util.List;

public interface INotificationCacheRepo {
    void saveToCache(ChatNotificationEvent notificationEvent);
    List<ChatNotificationEvent> popAll();

}
