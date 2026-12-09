package com.matreshka.chat_service.internal.domain;

import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Room id rules shared by HTTP, STOMP and storage.
 * A direct room's id is its two participant ids, sorted and joined with ':', so "b:a" and "a:b" are the same room.
 * Every lookup, stored message and topic uses the canonical form.
 */
public final class RoomIds {

    private static final String SEPARATOR = ":";
    private static final String TOPIC_PREFIX = "/topic/room/";

    private RoomIds() {
    }

    public static String of(String userA, String userB) {
        return Stream.of(userA, userB).sorted().collect(Collectors.joining(SEPARATOR));
    }

    public static String canonical(String roomId) {
        String[] participants = roomId.split(SEPARATOR);
        return participants.length == 2 ? of(participants[0], participants[1]) : roomId;
    }

    public static String topic(String roomId) {
        return TOPIC_PREFIX + canonical(roomId);
    }

    /** Canonical room id of a room topic destination, or null for any other destination. */
    public static String fromTopic(String destination) {
        if (destination == null || !destination.startsWith(TOPIC_PREFIX)) {
            return null;
        }
        return canonical(destination.substring(TOPIC_PREFIX.length()));
    }
}
