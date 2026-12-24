package com.matreshka.chat_service.internal.components;

import com.matreshka.chat_service.internal.repo.InMemoryRoomPresenceRepo;
import com.matreshka.chat_service.internal.repo.port.IRoomPresenceRepo;
import org.junit.jupiter.api.Test;
import org.springframework.dao.QueryTimeoutException;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RoomSubscriptionRegistryTest {

    private final InMemoryRoomPresenceRepo presenceRepo = new InMemoryRoomPresenceRepo();
    private final RoomSubscriptionRegistry registry = new RoomSubscriptionRegistry(presenceRepo);

    @Test
    void subscribedUserIsVisibleInRoom() {
        registry.subscribe("s1", "sub-1", "r1", "u1");

        assertThat(registry.isUserSubscribedToRoom("r1", "u1")).isTrue();
        assertThat(registry.isUserSubscribedToRoom("r1", "u2")).isFalse();
        assertThat(registry.isUserSubscribedToRoom("r2", "u1")).isFalse();
    }

    @Test
    void unsubscribeRemovesOnlyThatSubscription() {
        registry.subscribe("s1", "sub-1", "r1", "u1");
        registry.subscribe("s2", "sub-1", "r1", "u2");

        registry.unsubscribe("s1", "sub-1");

        assertThat(registry.isUserSubscribedToRoom("r1", "u1")).isFalse();
        assertThat(registry.isUserSubscribedToRoom("r1", "u2")).isTrue();
    }

    @Test
    void unsubscribeUnknownSubscriptionIsNoop() {
        registry.subscribe("s1", "sub-1", "r1", "u1");

        registry.unsubscribe("s1", "unknown");

        assertThat(registry.isUserSubscribedToRoom("r1", "u1")).isTrue();
    }

    @Test
    void sessionSubscribedToSeveralRoomsLeavesAllOnDisconnect() {
        registry.subscribe("s1", "sub-1", "r1", "u1");
        registry.subscribe("s1", "sub-2", "r2", "u1");
        registry.subscribe("s3", "sub-1", "r1", "u2");

        registry.unsubscribeSession("s1");

        assertThat(registry.isUserSubscribedToRoom("r1", "u1")).isFalse();
        assertThat(registry.isUserSubscribedToRoom("r2", "u1")).isFalse();
        assertThat(registry.isUserSubscribedToRoom("r1", "u2")).isTrue();
    }

    @Test
    void closingOneTabKeepsUserInRoomThroughOtherTab() {
        registry.subscribe("tab-1", "sub-1", "r1", "u1");
        registry.subscribe("tab-2", "sub-1", "r1", "u1");

        registry.unsubscribeSession("tab-1");

        assertThat(registry.isUserSubscribedToRoom("r1", "u1")).isTrue();
    }

    @Test
    void concurrentSubscribeAndUnsubscribeNeverLoseActiveSubscriber() throws Exception {
        int rounds = 2_000;
        CountDownLatch start = new CountDownLatch(1);

        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            List<Future<?>> tasks = new ArrayList<>();
            tasks.add(pool.submit(() -> {
                start.await();
                for (int i = 0; i < rounds; i++) {
                    registry.subscribe("leaving", "sub", "r1", "u1");
                    registry.unsubscribe("leaving", "sub");
                }
                return null;
            }));
            tasks.add(pool.submit(() -> {
                start.await();
                for (int i = 0; i < rounds; i++) {
                    registry.subscribe("staying-" + i, "sub", "r1", "u2");
                }
                return null;
            }));
            start.countDown();
            for (Future<?> task : tasks) {
                task.get(30, TimeUnit.SECONDS);
            }
        }

        assertThat(registry.isUserSubscribedToRoom("r1", "u2")).isTrue();
        assertThat(registry.isUserSubscribedToRoom("r1", "u1")).isFalse();
    }

    @Test
    void presenceIsSharedBetweenPods() {
        RoomSubscriptionRegistry otherPod = new RoomSubscriptionRegistry(presenceRepo);

        registry.subscribe("s1", "sub-1", "r1", "u1");

        assertThat(otherPod.isUserSubscribedToRoom("r1", "u1")).isTrue();
    }

    @Test
    void sameSessionIdOnAnotherPodDoesNotRemoveThisPodsSubscription() {
        RoomSubscriptionRegistry otherPod = new RoomSubscriptionRegistry(presenceRepo);
        registry.subscribe("0", "sub-1", "r1", "u1");
        otherPod.subscribe("0", "sub-1", "r1", "u1");

        otherPod.unsubscribeSession("0");

        assertThat(registry.isUserSubscribedToRoom("r1", "u1")).isTrue();
    }

    @Test
    void unavailablePresenceStoreTreatsUserAsAbsent() {
        IRoomPresenceRepo broken = mock(IRoomPresenceRepo.class);
        when(broken.isPresent(any(), any(), any())).thenThrow(new QueryTimeoutException("redis down"));

        assertThat(new RoomSubscriptionRegistry(broken).isUserSubscribedToRoom("r1", "u1")).isFalse();
    }
}
