package com.matreshka.notification_service.internal.components;

import com.google.api.core.SettableApiFuture;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;

class FirebaseUtilsTest {

    private final FirebaseUtils firebaseUtils = new FirebaseUtils(Runnable::run);

    @Test
    void completesWithApiFutureResult() {
        SettableApiFuture<String> apiFuture = SettableApiFuture.create();
        CompletableFuture<String> future = firebaseUtils.toCompletableFuture(apiFuture);

        apiFuture.set("msg-1");

        assertThat(future).isCompletedWithValue("msg-1");
    }

    @Test
    void propagatesApiFutureFailure() {
        SettableApiFuture<String> apiFuture = SettableApiFuture.create();
        CompletableFuture<String> future = firebaseUtils.toCompletableFuture(apiFuture);
        IllegalStateException failure = new IllegalStateException("boom");

        apiFuture.setException(failure);

        assertThat(future).isCompletedExceptionally();
        assertThat(future.exceptionNow()).isSameAs(failure);
    }
}
