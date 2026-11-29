package com.matreshka.notification_service.application;

import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.Notification;
import com.matreshka.notification_service.application.port.IPushNotificationSender;
import com.matreshka.notification_service.internal.components.FirebaseUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.CompletionException;

@Service
@RequiredArgsConstructor
@Slf4j
public class FirebasePushNotificationSender implements IPushNotificationSender {

    private final FirebaseUtils firebaseUtils;

    @Override
    public void sendPush(String token, String title, String body, Map<String, String> data, Runnable onUnregisteredToken) {
        Notification notification = Notification.builder()
                .setTitle(title)
                .setBody(body)
                .build();

        Message.Builder messageBuilder = Message.builder()
                .setToken(token)
                .setNotification(notification);

        data.forEach(messageBuilder::putData);

        Message message = messageBuilder.build();

        firebaseUtils.toCompletableFuture(FirebaseMessaging.getInstance().sendAsync(message))
                .thenAccept(id -> log.info("Push delivered to: {}", id))
                .exceptionally(ex -> {
                    log.error("Ошибка отправки пуша: {}", ex.getMessage());
                    Throwable cause = ex instanceof CompletionException ? ex.getCause() : ex;
                    if (cause instanceof FirebaseMessagingException fme
                            && fme.getMessagingErrorCode() == MessagingErrorCode.UNREGISTERED) {
                        onUnregisteredToken.run();
                    }
                    return null;
                });
    }
}
