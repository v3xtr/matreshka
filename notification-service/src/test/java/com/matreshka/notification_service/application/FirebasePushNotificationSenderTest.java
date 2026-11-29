package com.matreshka.notification_service.application;

import com.google.api.core.ApiFuture;
import com.google.api.core.SettableApiFuture;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MessagingErrorCode;
import com.matreshka.notification_service.internal.components.FirebaseUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FirebasePushNotificationSenderTest {

    @Mock
    private FirebaseUtils firebaseUtils;
    @Mock
    private FirebaseMessaging firebaseMessaging;
    @Mock
    private Runnable onUnregistered;

    private final ApiFuture<String> apiFuture = SettableApiFuture.create();
    private MockedStatic<FirebaseMessaging> staticMessaging;
    private FirebasePushNotificationSender sender;

    @BeforeEach
    void setUp() {
        staticMessaging = mockStatic(FirebaseMessaging.class);
        staticMessaging.when(FirebaseMessaging::getInstance).thenReturn(firebaseMessaging);
        when(firebaseMessaging.sendAsync(any(Message.class))).thenReturn(apiFuture);
        sender = new FirebasePushNotificationSender(firebaseUtils);
    }

    @AfterEach
    void tearDown() {
        staticMessaging.close();
    }

    @Test
    void successfulDeliveryDoesNotTouchToken() {
        when(firebaseUtils.toCompletableFuture(apiFuture)).thenReturn(CompletableFuture.completedFuture("msg-1"));

        sender.sendPush("tok", "title", "body", Map.of("k", "v"), onUnregistered);

        verify(firebaseMessaging).sendAsync(any(Message.class));
        verify(onUnregistered, never()).run();
    }

    @Test
    void unregisteredTokenTriggersCallback() {
        FirebaseMessagingException failure = messagingException(MessagingErrorCode.UNREGISTERED);
        when(firebaseUtils.toCompletableFuture(apiFuture)).thenReturn(CompletableFuture.failedFuture(failure));

        sender.sendPush("tok", "title", "body", Map.of(), onUnregistered);

        verify(onUnregistered).run();
    }

    @Test
    void otherFirebaseErrorKeepsToken() {
        FirebaseMessagingException failure = messagingException(MessagingErrorCode.UNAVAILABLE);
        when(firebaseUtils.toCompletableFuture(apiFuture)).thenReturn(CompletableFuture.failedFuture(failure));

        sender.sendPush("tok", "title", "body", Map.of(), onUnregistered);

        verify(onUnregistered, never()).run();
    }

    @Test
    void nonFirebaseErrorKeepsToken() {
        when(firebaseUtils.toCompletableFuture(apiFuture)).thenReturn(CompletableFuture.failedFuture(new IllegalStateException("boom")));

        sender.sendPush("tok", "title", "body", Map.of(), onUnregistered);

        verify(onUnregistered, never()).run();
    }

    private static FirebaseMessagingException messagingException(MessagingErrorCode code) {
        FirebaseMessagingException exception = mock(FirebaseMessagingException.class);
        when(exception.getMessagingErrorCode()).thenReturn(code);
        return exception;
    }
}
