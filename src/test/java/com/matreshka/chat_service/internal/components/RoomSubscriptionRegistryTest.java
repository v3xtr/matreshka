package com.matreshka.chat_service.internal.components;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RoomSubscriptionRegistryTest {

    private final RoomSubscriptionRegistry registry = new RoomSubscriptionRegistry();

    @Test
    void subscribedUserIsVisibleInRoom() {
        registry.subscribe("s1", "r1", "u1");

        assertThat(registry.isUserSubscribedToRoom("r1", "u1")).isTrue();
        assertThat(registry.isUserSubscribedToRoom("r1", "u2")).isFalse();
        assertThat(registry.isUserSubscribedToRoom("r2", "u1")).isFalse();
    }

    @Test
    void unsubscribeBySessionRemovesOnlyThatSessionUser() {
        registry.subscribe("s1", "r1", "u1");
        registry.subscribe("s2", "r1", "u2");

        registry.unsubscribeBySession("s1");

        assertThat(registry.isUserSubscribedToRoom("r1", "u1")).isFalse();
        assertThat(registry.isUserSubscribedToRoom("r1", "u2")).isTrue();
    }

    @Test
    void unsubscribeUnknownSessionIsNoop() {
        registry.subscribe("s1", "r1", "u1");

        registry.unsubscribeBySession("unknown");

        assertThat(registry.isUserSubscribedToRoom("r1", "u1")).isTrue();
    }

    @Test
    void unsubscribeAllByUserRemovesUserFromEveryRoom() {
        registry.subscribe("s1", "r1", "u1");
        registry.subscribe("s2", "r2", "u1");
        registry.subscribe("s3", "r1", "u2");

        registry.unsubscribeAllByUser("u1");

        assertThat(registry.isUserSubscribedToRoom("r1", "u1")).isFalse();
        assertThat(registry.isUserSubscribedToRoom("r2", "u1")).isFalse();
        assertThat(registry.isUserSubscribedToRoom("r1", "u2")).isTrue();
    }
}
