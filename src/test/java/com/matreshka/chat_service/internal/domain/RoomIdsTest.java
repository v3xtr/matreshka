package com.matreshka.chat_service.internal.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RoomIdsTest {

    @Test
    void roomIdIsIndependentOfParticipantOrder() {
        assertThat(RoomIds.of("b", "a")).isEqualTo("a:b");
        assertThat(RoomIds.of("a", "b")).isEqualTo("a:b");
    }

    @Test
    void canonicalSortsDirectRoomIdsAndKeepsOthers() {
        assertThat(RoomIds.canonical("b:a")).isEqualTo("a:b");
        assertThat(RoomIds.canonical("a:b")).isEqualTo("a:b");
        assertThat(RoomIds.canonical("group-1")).isEqualTo("group-1");
    }

    @Test
    void topicUsesCanonicalRoomId() {
        assertThat(RoomIds.topic("b:a")).isEqualTo("/topic/room/a:b");
    }

    @Test
    void fromTopicExtractsCanonicalRoomIdOnlyForRoomTopics() {
        assertThat(RoomIds.fromTopic("/topic/room/b:a")).isEqualTo("a:b");
        assertThat(RoomIds.fromTopic("/user/queue/errors")).isNull();
        assertThat(RoomIds.fromTopic(null)).isNull();
    }
}
