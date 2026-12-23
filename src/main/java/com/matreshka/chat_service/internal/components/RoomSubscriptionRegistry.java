package com.matreshka.chat_service.internal.components;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
@Slf4j
public class RoomSubscriptionRegistry {

    private final Map<String, Map<String, String>> roomMembers = new ConcurrentHashMap<>();

    private final Map<String, Subscription> subscriptions = new ConcurrentHashMap<>();

    public synchronized void subscribe(String sessionId, String subscriptionId, String roomId, String userId) {
        String key = key(sessionId, subscriptionId);
        Subscription previous = subscriptions.put(key, new Subscription(sessionId, roomId));
        if (previous != null) {
            removeMember(previous.roomId(), key);
        }
        roomMembers.computeIfAbsent(roomId, id -> new ConcurrentHashMap<>()).put(key, userId);
        log.debug("User {} subscribed to room {}", userId, roomId);
    }

    public synchronized void unsubscribe(String sessionId, String subscriptionId) {
        String key = key(sessionId, subscriptionId);
        Subscription subscription = subscriptions.remove(key);
        if (subscription != null) {
            removeMember(subscription.roomId(), key);
            log.debug("Session {} unsubscribed from room {}", sessionId, subscription.roomId());
        }
    }

    public synchronized void unsubscribeSession(String sessionId) {
        subscriptions.entrySet().removeIf(entry -> {
            if (!entry.getValue().sessionId().equals(sessionId)) {
                return false;
            }
            removeMember(entry.getValue().roomId(), entry.getKey());
            return true;
        });
    }

    public boolean isUserSubscribedToRoom(String roomId, String userId) {
        Map<String, String> members = roomMembers.get(roomId);
        return members != null && members.containsValue(userId);
    }

    private void removeMember(String roomId, String key) {
        Map<String, String> members = roomMembers.get(roomId);
        if (members == null) {
            return;
        }
        members.remove(key);
        if (members.isEmpty()) {
            roomMembers.remove(roomId);
        }
    }

    private static String key(String sessionId, String subscriptionId) {
        return sessionId + "/" + subscriptionId;
    }

    private record Subscription(String sessionId, String roomId) {
    }
}
