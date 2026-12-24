package com.matreshka.chat_service.internal.repo;

import com.matreshka.chat_service.internal.repo.port.IRoomPresenceRepo;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryRoomPresenceRepo implements IRoomPresenceRepo {

    private final Map<String, Map<String, Instant>> presence = new ConcurrentHashMap<>();

    @Override
    public void add(String roomId, String userId, String subscription, Instant expiresAt) {
        presence.computeIfAbsent(roomId + ":" + userId, key -> new ConcurrentHashMap<>()).put(subscription, expiresAt);
    }

    @Override
    public void remove(String roomId, String userId, String subscription) {
        presence.computeIfPresent(roomId + ":" + userId, (key, entries) -> {
            entries.remove(subscription);
            return entries.isEmpty() ? null : entries;
        });
    }

    @Override
    public boolean isPresent(String roomId, String userId, Instant now) {
        Map<String, Instant> entries = presence.get(roomId + ":" + userId);
        return entries != null && entries.values().stream().anyMatch(expiresAt -> expiresAt.isAfter(now));
    }
}
