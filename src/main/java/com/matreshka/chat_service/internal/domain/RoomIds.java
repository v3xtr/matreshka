package com.matreshka.chat_service.internal.domain;

import java.util.stream.Collectors;
import java.util.stream.Stream;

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

    public static String fromTopic(String destination) {
        if (destination == null || !destination.startsWith(TOPIC_PREFIX)) {
            return null;
        }
        return canonical(destination.substring(TOPIC_PREFIX.length()));
    }
}
