package com.matreshka.notification_service.application.port;

import java.util.Map;

public interface IPushNotificationSender {
    void sendPush(String token, String title, String body, Map<String, String> data, Runnable onUnregisteredToken);
}
